package com.dremarc.zafiro.data.voice

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.core.content.FileProvider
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
import java.security.MessageDigest

/**
 * App de voz local que se instala aparte: el motor oficial de sherpa-onnx con la voz Piper
 * es_MX «claude». Valores fijados; cambiar de versión exige cambiarlos todos.
 */
object VoiceAddonSpec {
    const val URL = "https://huggingface.co/csukuangfj2/sherpa-onnx-apk/resolve/main/tts-engine-new/2.0.3/" +
        "sherpa-onnx-2.0.3-arm64-v8a-spa-tts-engine-vits-piper-es_MX-claude-high.apk"
    const val SIZE = 90_089_762L
    const val SHA256 = "1996b6301b6bf15b6aef95f776f5f1e477c0207b8940ce7cfa48a8727eb1aa42"
    const val PACKAGE = "com.k2fsa.sherpa.onnx.tts.engine"
    const val SIGNER = "030a90bdd6e4c5eef1e161acfa6455a912c45cb2423b64df449ca88fdee097bb"

    /** Solo se entrega al instalador el archivo exacto, del paquete y la firma fijados. */
    fun trusted(size: Long, sha256: String, packageName: String?, signers: List<String>): Boolean =
        size == SIZE && sha256 == SHA256 && packageName == PACKAGE && signers == listOf(SIGNER)

    /** La voz solo habla español; un texto en otro idioma sonaría mal. */
    fun canRead(installed: Boolean, language: String, length: Int, maxLength: Int): Boolean =
        installed && language.substringBefore('-').lowercase() in setOf("es", "spa") && length in 1..maxLength
}

sealed interface AddonState {
    data object Idle : AddonState
    data class Downloading(val progress: Float) : AddonState
    data object Ready : AddonState
    data class Failed(val message: String) : AddonState
}

/** Descarga, verifica y entrega al instalador de Android el complemento de voz. */
class VoiceAddon(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val apk = File(app.cacheDir, "update/voz-claude.apk")

    private val _state = MutableStateFlow<AddonState>(AddonState.Idle)
    val state: StateFlow<AddonState> = _state.asStateFlow()

    init {
        // Una descarga a medias de otra sesión no sirve.
        apk.delete()
    }

    /** Instalado y con la firma fijada: otra app con el mismo nombre no recibe ningún texto. */
    fun installed(): Boolean = runCatching {
        signers(app.packageManager.getPackageInfo(VoiceAddonSpec.PACKAGE, signingFlags())) == listOf(VoiceAddonSpec.SIGNER)
    }.getOrDefault(false)

    /** Tras volver del instalador: el archivo descargado ya no hace falta. */
    fun refresh() {
        if (installed() && job?.isActive != true) {
            apk.delete()
            _state.value = AddonState.Idle
        }
    }

    fun download(onReady: () -> Unit) {
        if (job?.isActive == true) return
        _state.value = AddonState.Downloading(0f)
        job = scope.launch {
            try {
                apk.parentFile?.mkdirs()
                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                val call = CLIENT.newCall(Request.Builder().url(VoiceAddonSpec.URL).build())
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException(tr("El servidor respondió {0}", response.code))
                    val body = response.body ?: throw IOException(tr("Respuesta vacía"))
                    body.byteStream().use { input ->
                        apk.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                done += read
                                if (done > VoiceAddonSpec.SIZE) throw IOException(tr("el archivo descargado no coincide con el publicado"))
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                _state.value = AddonState.Downloading((done * 100 / VoiceAddonSpec.SIZE) / 100f)
                            }
                        }
                    }
                }
                val sha256 = hex(digest.digest())
                val archive = app.packageManager.getPackageArchiveInfo(apk.path, signingFlags())
                if (!VoiceAddonSpec.trusted(done, sha256, archive?.packageName, signers(archive))) {
                    throw IOException(tr("el archivo descargado no coincide con el publicado"))
                }
                ensureActive()
                _state.value = AddonState.Ready
                onReady()
            } catch (e: Exception) {
                // Si se canceló, cancel() ya borró; no tocar el archivo de una descarga posterior.
                ensureActive()
                apk.delete()
                _state.value = AddonState.Failed(tr("No se pudo descargar: {0}", e.message))
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        apk.delete()
        _state.value = AddonState.Idle
    }

    /** Abre el instalador de Android; el usuario confirma allí. */
    fun install() {
        if (!apk.exists()) return cancel()
        val intent = if (!app.packageManager.canRequestPackageInstalls()) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
        } else {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", apk)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        open(intent)
    }

    fun uninstall() = open(Intent(Intent.ACTION_DELETE, Uri.parse("package:${VoiceAddonSpec.PACKAGE}")))

    private fun open(intent: Intent) {
        runCatching { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { _state.value = AddonState.Failed(tr("No se pudo abrir el instalador: {0}", it.message)) }
    }

    @Suppress("DEPRECATION")
    private fun signingFlags(): Int = PackageManager.GET_SIGNATURES or
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo?): List<String> {
        val modern = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info?.signingInfo?.apkContentsSigners else null
        return (modern ?: info?.signatures).orEmpty().map {
            hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))
        }
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    /** Longitud máxima que acepta Android en una sola frase. */
    val maxLength: Int get() = TextToSpeech.getMaxSpeechInputLength()

    private companion object {
        val CLIENT: OkHttpClient by lazy { OkHttpClient() }
    }
}
