package com.dremarc.zafiro.data.localai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.dremarc.zafiro.domain.model.NativeLease
import com.dremarc.zafiro.domain.model.NativeLocal
import com.dremarc.zafiro.domain.model.NativeLocalEngine
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream

data class LocalAiState(
    val enabled: Boolean,
    val model: LocalModelSpec,
    val installed: Boolean,
    val hasFiles: Boolean,
    val step: String? = null,
    val progress: Float = 0f,
    val error: String? = null,
    val closable: Set<String> = emptySet(),
    val never: Set<String> = emptySet(),
    val phoneData: Boolean = false,
    val webAnswers: Boolean = false,
)

class LocalAi private constructor(context: Context) : NativeLocalEngine {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("local_ai", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val files = LocalAiFiles(app)
    private val server = LocalServer(app, files) { freeMemory(it) }
    private var job: Job? = null

    private val _state: MutableStateFlow<LocalAiState>
    val state: StateFlow<LocalAiState>

    init {
        val spec = LocalAiSpec.model(prefs.getString(KEY_MODEL, null))
        _state = MutableStateFlow(
            LocalAiState(
                enabled = prefs.getBoolean(KEY_ENABLED, false),
                model = spec,
                installed = files.installed(spec),
                hasFiles = files.root.exists(),
                closable = prefs.getStringSet(KEY_CLOSABLE, emptySet()).orEmpty().toSet(),
                never = prefs.getStringSet(KEY_NEVER, emptySet()).orEmpty().toSet(),
                phoneData = prefs.getBoolean(KEY_PHONE, false),
                webAnswers = prefs.getBoolean(KEY_WEB, false),
            ),
        )
        state = _state.asStateFlow()
        register()
        scope.launch { server.killStale() }
    }

    override val apiKey: String by lazy {
        prefs.getString(KEY_API, null) ?: ByteArray(32).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
            .also { prefs.edit().putString(KEY_API, it).commit() }
    }

    override val model: String get() = state.value.model.label

    override suspend fun open(): NativeLease = server.open(state.value.model, apiKey)

    private suspend fun freeMemory(spec: LocalModelSpec) {
        try {
            RamFreer.free(app, spec, state.value.closable, state.value.never)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = tr("No se pudo liberar memoria: {0}", e.message)) }
        }
    }

    fun isMetered(): Boolean =
        app.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true

    fun downloadSize(spec: LocalModelSpec): Long =
        (if (files.engineInstalled()) 0 else LocalAiSpec.ENGINE_SIZE) +
            (if (files.modelInstalled(spec)) 0 else spec.size)

    fun selectModel(spec: LocalModelSpec) {
        if (job?.isActive == true || spec == state.value.model) return
        server.stop()
        prefs.edit().putString(KEY_MODEL, spec.id).apply()
        _state.update { it.copy(model = spec, installed = files.installed(spec), error = null) }
        register()
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.update { it.copy(enabled = enabled, error = null) }
        register()
        if (!enabled) server.stop()
    }

    fun setPhoneData(on: Boolean) {
        prefs.edit().putBoolean(KEY_PHONE, on).apply()
        _state.update { it.copy(phoneData = on) }
    }

    fun setWebAnswers(on: Boolean) {
        prefs.edit().putBoolean(KEY_WEB, on).apply()
        _state.update { it.copy(webAnswers = on) }
    }

    fun isOnline(): Boolean {
        val manager = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun download(allowMetered: Boolean) {
        if (job?.isActive == true) return
        val spec = state.value.model
        _state.update { it.copy(step = tr("Motor de IA"), progress = 0f, error = null) }
        job = scope.launch {
            try {
                files.tmp.deleteRecursively()
                files.tmp.mkdirs()
                val needed = downloadSize(spec) +
                    (if (files.engineInstalled()) 0 else LocalAiSpec.ENGINE_UNPACKED_SIZE) + SPACE_MARGIN
                if (files.tmp.usableSpace < needed) throw IOException(tr("No hay espacio suficiente"))
                if (!files.engineInstalled()) installEngine(allowMetered)
                if (!files.modelInstalled(spec)) installModel(spec, allowMetered)
                ensureActive()
                _state.update { it.copy(step = null, installed = true, hasFiles = true) }
                setEnabled(true)
            } catch (e: Exception) {
                ensureActive()
                _state.update {
                    it.copy(step = null, hasFiles = files.root.exists(), error = tr("No se pudo descargar: {0}", e.message))
                }
            } finally {
                files.tmp.deleteRecursively()
            }
        }
    }

    fun cancelDownload() {
        job?.cancel()
        job = null
        _state.update { it.copy(step = null, installed = files.installed(it.model), hasFiles = files.root.exists()) }
        register()
    }

    fun delete() {
        cancelDownload()
        setEnabled(false)
        files.root.deleteRecursively()
        _state.update { it.copy(installed = false, hasFiles = false) }
        register()
    }

    fun mark(packageName: String, closable: Boolean, never: Boolean) {
        if (!RamSelection.isValidPackage(packageName)) return
        _state.update {
            it.copy(
                closable = if (closable) it.closable + packageName else it.closable - packageName,
                never = if (never) it.never + packageName else it.never - packageName,
            )
        }
        prefs.edit().putStringSet(KEY_CLOSABLE, state.value.closable).putStringSet(KEY_NEVER, state.value.never).apply()
    }

    private fun register() {
        val current = _state.value
        NativeLocal.engine = if (current.enabled && current.installed) this else null
    }

    private suspend fun installEngine(allowMetered: Boolean) {
        val archive = File(files.tmp, "engine.tar.gz")
        fetch(
            LocalAiSpec.ENGINE_URL, archive, LocalAiSpec.ENGINE_SIZE, LocalAiSpec.ENGINE_SHA256,
            tr("Motor de IA"), allowMetered,
        )
        val unpacked = File(files.tmp, "engine")
        GZIPInputStream(archive.inputStream().buffered()).use {
            TarExtractor.extract(it, LocalAiSpec.ENGINE_PREFIX, LocalAiSpec.ENGINE_FILES.keys, unpacked)
        }
        archive.delete()
        if (!files.engineVerified(unpacked)) throw IOException(tr("el archivo descargado no coincide con el publicado"))
        File(unpacked, LocalAiSpec.SERVER).setExecutable(true, true)
        files.engine.deleteRecursively()
        files.engine.parentFile?.mkdirs()
        if (!unpacked.renameTo(files.engine)) throw IOException(tr("No se pudo instalar el motor de IA"))
    }

    private suspend fun installModel(spec: LocalModelSpec, allowMetered: Boolean) {
        val part = File(files.tmp, spec.file)
        fetch(spec.url, part, spec.size, spec.sha256, tr("Modelo {0}", spec.label), allowMetered)
        val target = files.model(spec)
        target.parentFile?.mkdirs()
        target.delete()
        if (!part.renameTo(target)) throw IOException(tr("No se pudo instalar el modelo"))
        files.markVerified(spec)
    }

    private suspend fun fetch(
        url: String,
        file: File,
        size: Long,
        sha256: String,
        step: String,
        allowMetered: Boolean,
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        var shown = -1
        CLIENT.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException(tr("El servidor respondió {0}", response.code))
            val body = response.body ?: throw IOException(tr("Respuesta vacía"))
            body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        done += read
                        if (done > size) throw IOException(tr("el archivo descargado no coincide con el publicado"))
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        val percent = (done * 100 / size).toInt()
                        if (percent != shown) {
                            shown = percent
                            if (!allowMetered && isMetered()) throw IOException(tr("Se perdió el Wi-Fi"))
                            _state.update { it.copy(step = step, progress = percent / 100f) }
                        }
                    }
                }
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (done != size || hash != sha256) throw IOException(tr("el archivo descargado no coincide con el publicado"))
    }

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_MODEL = "model"
        private const val KEY_API = "api_key"
        private const val KEY_CLOSABLE = "closable"
        private const val KEY_NEVER = "never_close"
        private const val KEY_PHONE = "phone_data"
        private const val KEY_WEB = "web_answers"
        private const val SPACE_MARGIN = 200_000_000L

        private val CLIENT: OkHttpClient by lazy { OkHttpClient() }

        @Volatile private var instance: LocalAi? = null

        fun shared(context: Context): LocalAi =
            instance ?: synchronized(this) { instance ?: LocalAi(context).also { instance = it } }
    }
}
