package com.dremarc.zafiro.i18n

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

data class LanguagesState(
    val available: List<Language> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

/** Descarga paquetes de idioma desde el release de GitHub de esta versión y recuerda el elegido. */
class LanguageManager(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    private val prefs = context.getSharedPreferences("i18n", Context.MODE_PRIVATE)
    private val folder = File(context.filesDir, "lang")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    // Petición que llega mientras hay una descarga en curso: se ejecuta al terminar.
    private var queued: (() -> Unit)? = null

    private val _state = MutableStateFlow(LanguagesState())
    val state: StateFlow<LanguagesState> = _state.asStateFlow()

    init {
        val code = prefs.getString(KEY_CODE, null)
        if (code != null) {
            val saved = runCatching { parsePack(packFile(code).readText()) }.getOrNull()
            if (saved != null) I18n.use(code, saved)
            // Tras actualizar la app puede haber textos nuevos, o el paquete guardado no se leyó: se vuelve a bajar.
            if (saved == null || prefs.getLong(KEY_APP_VERSION, 0) != appVersion()) select(code)
        }
    }

    fun refresh() = run {
        val list = parseIndex(download(INDEX, MAX_INDEX))
        _state.value = _state.value.copy(available = list)
    }

    fun select(code: String) {
        if (code == I18n.BASE) {
            prefs.edit().remove(KEY_CODE).apply()
            I18n.use(I18n.BASE, emptyMap())
            return
        }
        run {
            require(isLanguageCode(code)) { "código no válido" }
            val text = download("$code.json", MAX_PACK)
            val pack = parsePack(text)
            folder.mkdirs()
            packFile(code).writeText(text)
            prefs.edit().putString(KEY_CODE, code).putLong(KEY_APP_VERSION, appVersion()).apply()
            I18n.use(code, pack)
        }
    }

    private fun run(block: () -> Unit) {
        synchronized(lock) {
            if (_state.value.busy) {
                queued = block
                return
            }
            _state.value = _state.value.copy(busy = true, error = null)
        }
        scope.launch {
            val error = try {
                block()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                tr("No se pudo descargar: {0}", e.message)
            }
            val next = synchronized(lock) {
                _state.value = _state.value.copy(busy = false, error = error)
                queued.also { queued = null }
            }
            next?.let { this@LanguageManager.run(it) }
        }
    }

    private fun download(name: String, limit: Long): String =
        httpClient.newCall(Request.Builder().url("$RELEASES_URL/build-${appVersion()}/$name").build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val source = response.body?.source() ?: throw IOException(tr("Respuesta vacía"))
            if (source.request(limit + 1)) throw IOException(tr("El archivo es demasiado grande"))
            source.readUtf8()
        }

    private fun packFile(code: String) = File(folder, "$code.json")

    private fun appVersion(): Long =
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    private companion object {
        // Los releases son inmutables: los paquetes se publican junto al APK de cada versión.
        const val RELEASES_URL = "https://github.com/ZafiroBotAss/ZafiroBot/releases/download"
        const val INDEX = "index.json"
        const val MAX_INDEX = 20_000L
        const val MAX_PACK = 300_000L
        const val KEY_CODE = "code"
        const val KEY_APP_VERSION = "app_version"
    }
}
