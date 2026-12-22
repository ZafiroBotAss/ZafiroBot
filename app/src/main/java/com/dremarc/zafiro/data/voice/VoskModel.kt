package com.dremarc.zafiro.data.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Vosk sin conexión, que se baja aparte para no engordar la APK:
 * 1. el motor (libvosk.so) sale del paquete oficial publicado en Maven Central, con huella fijada;
 * 2. el modelo pequeño de español sale de la web oficial de Vosk.
 * Cambiar de versión exige cambiar todos los valores juntos.
 */
object VoskSpec {
    const val ENGINE_URL = "https://repo1.maven.org/maven2/com/alphacephei/vosk-android/0.3.75/vosk-android-0.3.75.aar"
    const val ENGINE_SIZE = 13_472_638L
    const val ENGINE_SHA256 = "ab2f8b91ac8051561aa325546b35fed9a68b36b8121bac5c6fb927525c4adfad"
    const val LIB_ENTRY = "jni/arm64-v8a/libvosk.so"
    const val LIB_SHA256 = "06965ebb4e5eb3a9e4a815755e178d9553392e3fe8d3d368ac46952ad3694173"

    const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
    const val MODEL_NAME = "vosk-model-small-es-0.42"

    /** El zip pesa unos 39 MB; se aceptan márgenes por si el servidor lo vuelve a comprimir. */
    const val MODEL_MIN_ZIP = 20L * 1024 * 1024
    const val MODEL_MAX_ZIP = 80L * 1024 * 1024

    /** Tope al descomprimir, para que un zip roto o tramposo no llene el teléfono. */
    const val MODEL_MAX_UNPACKED = 250L * 1024 * 1024

    /** Archivos sin los que el modelo no sirve. */
    val REQUIRED = listOf("am/final.mdl", "conf/mfcc.conf")

    /**
     * Ruta segura dentro de la carpeta del modelo para una entrada del zip, o null si se sale de
     * ella (zip slip) o es la carpeta raíz. Quita la primera carpeta ("vosk-model-small-es-0.42/").
     */
    fun safeRelativePath(entry: String): String? {
        val clean = entry.replace('\\', '/').trimStart('/')
        val rest = clean.substringAfter('/', "")
        if (rest.isBlank()) return null
        val parts = rest.split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.any { it == ".." || it == "." }) return null
        return parts.joinToString("/")
    }

    fun complete(files: Set<String>): Boolean = REQUIRED.all { it in files } && files.any { it.startsWith("graph/") }
}

sealed interface VoskState {
    data object Missing : VoskState
    data class Downloading(val step: String, val progress: Float) : VoskState
    data object Ready : VoskState
    data class Failed(val message: String) : VoskState
}

/** Baja, verifica y borra el motor y el modelo de Vosk. Todo queda en la carpeta privada de la app. */
class VoskDownloader private constructor(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _state = MutableStateFlow<VoskState>(if (VoskFiles.ready(app)) VoskState.Ready else VoskState.Missing)
    val state: StateFlow<VoskState> = _state.asStateFlow()

    fun download() {
        if (job?.isActive == true) return
        _state.value = VoskState.Downloading(tr("Motor de voz"), 0f)
        job = scope.launch {
            val temp = File(app.cacheDir, "vosk")
            try {
                temp.deleteRecursively()
                temp.mkdirs()
                installEngine(temp)
                ensureActive()
                installModel(temp)
                ensureActive()
                _state.value = VoskState.Ready
            } catch (e: Exception) {
                ensureActive()
                _state.value = VoskState.Failed(tr("No se pudo descargar: {0}", e.message))
            } finally {
                temp.deleteRecursively()
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        File(app.cacheDir, "vosk").deleteRecursively()
        _state.value = if (VoskFiles.ready(app)) VoskState.Ready else VoskState.Missing
    }

    fun delete() {
        cancel()
        VoskRuntime.unload()
        VoskFiles.root(app).deleteRecursively()
        _state.value = VoskState.Missing
    }

    private suspend fun installEngine(temp: File) {
        val lib = VoskFiles.library(app)
        if (lib.exists() && sha256(lib) == VoskSpec.LIB_SHA256) return
        val aar = File(temp, "vosk.aar")
        val (size, hash) = fetch(VoskSpec.ENGINE_URL, aar, VoskSpec.ENGINE_SIZE, tr("Motor de voz"))
        if (size != VoskSpec.ENGINE_SIZE || hash != VoskSpec.ENGINE_SHA256) {
            throw IOException(tr("el archivo descargado no coincide con el publicado"))
        }
        val out = File(temp, "libvosk.so")
        ZipInputStream(aar.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == VoskSpec.LIB_ENTRY) {
                    out.outputStream().use { zip.copyTo(it) }
                    break
                }
            }
        }
        if (!out.exists() || sha256(out) != VoskSpec.LIB_SHA256) throw IOException(tr("el archivo descargado no coincide con el publicado"))
        lib.parentFile?.mkdirs()
        lib.delete()
        if (!out.renameTo(lib)) out.copyTo(lib, overwrite = true)
    }

    private suspend fun installModel(temp: File) {
        if (VoskFiles.modelReady(app)) return
        val zipFile = File(temp, "model.zip")
        val (size, _) = fetch(VoskSpec.MODEL_URL, zipFile, VoskSpec.MODEL_MAX_ZIP, tr("Modelo de español"))
        if (size < VoskSpec.MODEL_MIN_ZIP) throw IOException(tr("el archivo descargado no coincide con el publicado"))
        val unpacked = File(temp, "model")
        val files = mutableSetOf<String>()
        var total = 0L
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val relative = VoskSpec.safeRelativePath(entry.name) ?: continue
                val target = File(unpacked, relative)
                if (!target.canonicalPath.startsWith(unpacked.canonicalPath + File.separator)) continue
                if (entry.isDirectory) {
                    target.mkdirs()
                    continue
                }
                target.parentFile?.mkdirs()
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > VoskSpec.MODEL_MAX_UNPACKED) throw IOException(tr("el archivo descargado no coincide con el publicado"))
                        output.write(buffer, 0, read)
                    }
                }
                files += relative
            }
        }
        if (!VoskSpec.complete(files)) throw IOException(tr("el modelo descargado está incompleto"))
        val model = VoskFiles.model(app)
        model.deleteRecursively()
        model.parentFile?.mkdirs()
        if (!unpacked.renameTo(model)) {
            unpacked.copyRecursively(model, overwrite = true)
        }
        File(model, VoskFiles.MARKER).writeText(VoskSpec.MODEL_NAME)
    }

    /** Baja [url] a [file] sin pasar de [maxBytes]. Devuelve tamaño y huella SHA-256. */
    private suspend fun fetch(url: String, file: File, maxBytes: Long, step: String): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        CLIENT.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException(tr("El servidor respondió {0}", response.code))
            val body = response.body ?: throw IOException(tr("Respuesta vacía"))
            val expected = body.contentLength().takeIf { it > 0 } ?: maxBytes
            body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        done += read
                        if (done > maxBytes) throw IOException(tr("el archivo descargado no coincide con el publicado"))
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        _state.value = VoskState.Downloading(step, (done.toFloat() / expected).coerceIn(0f, 1f))
                    }
                }
            }
        }
        return done to hex(digest.digest())
    }

    companion object {
        private val CLIENT: OkHttpClient by lazy { OkHttpClient() }

        @Volatile private var instance: VoskDownloader? = null

        /** Uno solo para toda la app: la descarga sigue aunque salgas de Ajustes. */
        fun shared(context: Context): VoskDownloader =
            instance ?: synchronized(this) { instance ?: VoskDownloader(context).also { instance = it } }
    }
}

/** Dónde vive Vosk dentro de la carpeta privada de la app. */
object VoskFiles {
    const val MARKER = ".zafiro-ok"

    fun root(context: Context): File = File(context.applicationContext.filesDir, "vosk")
    fun library(context: Context): File = File(root(context), "lib/libvosk.so")
    fun model(context: Context): File = File(root(context), VoskSpec.MODEL_NAME)

    fun modelReady(context: Context): Boolean = File(model(context), MARKER).exists()

    /** Motor y modelo en su sitio. La huella del motor se revisa de nuevo antes de cargarlo. */
    fun ready(context: Context): Boolean = library(context).exists() && modelReady(context)
}

/**
 * Carga el motor y el modelo una sola vez y los suelta tras un rato sin usar (usa ~300 MB de RAM
 * y HyperOS cierra las apps que gastan mucho).
 */
object VoskRuntime {
    private const val IDLE_UNLOAD_MS = 2 * 60_000L
    private val main = Handler(Looper.getMainLooper())
    private var loaded: org.vosk.Model? = null
    private var libraryLoaded = false
    /** Quién necesita el modelo cargado todo el rato (la palabra de activación «Zafiro»). */
    private var holds = 0
    private val unloadTask = Runnable { if (holds == 0) unload() }

    /** Lento (segundos): llamar fuera del hilo principal. */
    @Synchronized
    fun model(context: Context): org.vosk.Model {
        main.removeCallbacks(unloadTask)
        loaded?.let { return it }
        loadLibrary(context)
        val model = org.vosk.Model(VoskFiles.model(context).absolutePath)
        loaded = model
        return model
    }

    /** Carga el modelo y lo mantiene en memoria hasta [release]. Lento: fuera del hilo principal. */
    @Synchronized
    fun hold(context: Context): org.vosk.Model {
        val model = model(context)
        holds++
        return model
    }

    /** ¿[model] sigue cargado? Llamar dentro de `synchronized(VoskRuntime)` antes de usarlo. */
    @Synchronized
    fun isCurrent(model: org.vosk.Model?): Boolean = model != null && model === loaded

    /** Ya no hace falta tenerlo siempre cargado: se suelta tras el rato normal sin uso. */
    @Synchronized
    fun release() {
        if (holds > 0) holds--
        if (holds == 0) idle()
    }

    /** La sesión terminó: si nadie lo vuelve a pedir pronto, se libera la memoria. */
    fun idle() {
        main.removeCallbacks(unloadTask)
        main.postDelayed(unloadTask, IDLE_UNLOAD_MS)
    }

    @Synchronized
    fun unload() {
        main.removeCallbacks(unloadTask)
        holds = 0
        runCatching { loaded?.close() }
        loaded = null
    }

    @Synchronized
    private fun loadLibrary(context: Context) {
        if (libraryLoaded) return
        val lib = VoskFiles.library(context)
        // Solo se ejecuta el binario exacto publicado; uno cambiado en disco no se carga.
        if (!lib.exists() || sha256(lib) != VoskSpec.LIB_SHA256) throw IOException(tr("Vosk no está instalado o está dañado"))
        System.load(lib.absolutePath)
        // JNA busca «vosk» aquí; como ya está cargada, Android devuelve la misma.
        System.setProperty("jna.library.path", lib.parentFile!!.absolutePath)
        libraryLoaded = true
    }
}

private fun sha256(file: File): String = file.inputStream().use { sha256(it) }

private fun sha256(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
    }
    return hex(digest.digest())
}

private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
