package com.dremarc.zafiro.data.update

import com.dremarc.zafiro.i18n.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: ReleaseUpdate) : UpdateState
    data class Downloading(val progress: Float?) : UpdateState
    data class Ready(val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Busca versiones nuevas en GitHub Releases y abre el instalador de Android. */
class AppUpdater(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    val versionName: String = packageInfo.versionName.orEmpty()
    val installedVersionCode = PackageInfoCompat.getLongVersionCode(packageInfo)

    /** [silent]: al abrir la app no se muestran errores ni "ya está al día". */
    fun check(silent: Boolean) {
        if (job?.isActive == true) return
        job = scope.launch {
            if (!silent) _state.value = UpdateState.Checking
            try {
                val update = fetchLatest()
                _state.value = when {
                    update != null -> UpdateState.Available(update)
                    silent -> UpdateState.Idle
                    else -> UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!silent) _state.value = UpdateState.Failed(tr("No se pudo buscar: {0}", e.message))
            }
        }
    }

    fun fetchLatest(): ReleaseUpdate? {
        val request = Request.Builder()
            .url(RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .build()
        val body = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException(tr("GitHub respondió {0}", response.code))
            response.body?.string().orEmpty()
        }
        return findUpdate(body, installedVersionCode)
    }

    fun download(update: ReleaseUpdate) {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = UpdateState.Downloading(null)
            val file = File(context.cacheDir, "update/Z4firo.apk")
            try {
                file.parentFile?.mkdirs()
                val digest = MessageDigest.getInstance("SHA-256")
                httpClient.newCall(Request.Builder().url(update.url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException(tr("GitHub respondió {0}", response.code))
                    val body = response.body ?: throw IOException(tr("Respuesta vacía"))
                    val total = body.contentLength()
                    var done = 0L
                    var shown = -1
                    body.byteStream().use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                done += read
                                val percent = if (total > 0) (done * 100 / total).toInt() else -1
                                if (percent != shown) {
                                    shown = percent
                                    _state.value = UpdateState.Downloading(percent / 100f)
                                }
                            }
                        }
                    }
                }
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (update.sha256 != null && !actual.equals(update.sha256, ignoreCase = true)) {
                    throw IOException(tr("el archivo descargado no coincide con el publicado"))
                }
                _state.value = UpdateState.Ready(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                file.delete()
                _state.value = UpdateState.Failed(tr("No se pudo descargar: {0}", e.message))
            }
        }
    }

    /** Android comprueba la firma antes de instalar; los datos de la app se conservan. */
    fun install(apk: File) {
        val intent = if (!context.packageManager.canRequestPackageInstalls()) {
            // Primer uso: el usuario debe permitir instalar desde Z4firo y volver a pulsar.
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
        } else {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            _state.value = UpdateState.Failed(tr("No se pudo abrir el instalador: {0}", e.message))
        }
    }

    fun dismiss() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    private companion object {
        const val RELEASES_URL = "https://api.github.com/repos/ZafiroBotAss/ZafiroBot/releases?per_page=30"
    }
}
