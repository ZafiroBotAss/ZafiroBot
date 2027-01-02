package com.dremarc.zafiro.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import com.dremarc.zafiro.voice.ConfirmationLevel
import com.dremarc.zafiro.voice.ConfirmationPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Si Zafiro puede tocar una app: está en la lista, falta añadirla o nunca se puede. */
/** SENSITIVE: está en la lista de apps sensibles; Zafiro no la toca y nunca puede estar en la lista permitida. */
enum class AppAccess { ALLOWED, NOT_IN_LIST, BLOCKED, NO_APP, SENSITIVE }

/**
 * Lista de apps que el usuario deja controlar. Vacía por defecto. Las apps que bloquea
 * [ScreenActionPolicy] (bancos, contraseñas, datos personales de Google, ajustes de seguridad,
 * el propio Zafiro) nunca entran, aunque se guarden a mano. Tampoco las de la lista de apps sensibles.
 */
object AllowedAppsPolicy {

    /** Navegadores y la app de Google: dentro cabe cualquier web, incluida la de un banco. */
    private val BROWSERS = setOf(
        "com.google.android.googlequicksearchbox", "com.android.chrome", "com.chrome.beta", "com.chrome.dev",
        "com.chrome.canary", "org.mozilla.firefox", "org.mozilla.focus", "com.microsoft.emmx", "com.opera.mini.native",
        "com.sec.android.app.sbrowser", "com.brave.browser", "com.vivaldi.browser", "com.duckduckgo.mobile.android",
        "com.mi.globalbrowser", "com.kiwibrowser.browser", "com.ucmobile.intl",
    )

    /** [installedBrowsers]: las apps del teléfono que abren cualquier dirección web. */
    fun isBrowser(packageName: String, installedBrowsers: Set<String> = emptySet()): Boolean {
        val pkg = packageName.trim().lowercase()
        return pkg in BROWSERS || "browser" in pkg || installedBrowsers.any { it.equals(pkg, ignoreCase = true) }
    }

    fun canBeAllowed(
        packageName: String?,
        ownPackage: String? = null,
        browsers: Set<String> = emptySet(),
        sensitive: Set<String> = emptySet(),
    ): Boolean {
        val pkg = packageName?.trim()?.lowercase()
        return !pkg.isNullOrEmpty() && ScreenActionPolicy.blockReason(pkg, ownPackage = ownPackage) == null &&
            !isBrowser(pkg, browsers) && !SensitiveAppsPolicy.isSensitive(pkg, sensitive)
    }

    fun normalize(
        packages: Collection<String>,
        ownPackage: String? = null,
        browsers: Set<String> = emptySet(),
        sensitive: Set<String> = emptySet(),
    ): Set<String> =
        packages.map { it.trim().lowercase() }.filter { canBeAllowed(it, ownPackage, browsers, sensitive) }.toSet()

    fun access(
        packageName: String?,
        allowed: Set<String>,
        ownPackage: String? = null,
        windowClass: String? = null,
        windowTitle: String? = null,
        browsers: Set<String> = emptySet(),
        sensitive: Set<String> = emptySet(),
    ): AppAccess {
        val pkg = packageName?.trim()?.lowercase()
        if (pkg.isNullOrEmpty()) return AppAccess.NO_APP
        if (SensitiveAppsPolicy.isSensitive(pkg, sensitive)) return AppAccess.SENSITIVE
        if (ScreenActionPolicy.blockReason(pkg, windowClass, windowTitle, ownPackage) != null || isBrowser(pkg, browsers)) {
            return AppAccess.BLOCKED
        }
        return if (pkg in normalize(allowed, ownPackage, browsers, sensitive)) AppAccess.ALLOWED else AppAccess.NOT_IN_LIST
    }
}

/** Guarda la lista en el teléfono (solo nombres de paquete; nada de lo que hay en pantalla). */
class AllowedAppsStore private constructor(context: Context) {
    private val packages = context.applicationContext.packageManager
    @Volatile private var cachedBrowsers: Pair<Long, Set<String>>? = null
    private val own = context.packageName
    private val sensitive = SensitiveAppsStore.get(context)
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _allowed = MutableStateFlow(read())
    val allowed: StateFlow<Set<String>> = _allowed.asStateFlow()

    /** Cuánto pregunta el control de apps; por defecto, cada paso. */
    var level: ConfirmationLevel
        get() = ConfirmationPolicy.parse(prefs.getString(KEY_LEVEL, null))
        set(value) {
            prefs.edit().putString(KEY_LEVEL, value.name).apply()
        }

    fun access(packageName: String?, windowClass: String? = null, windowTitle: String? = null): AppAccess =
        AllowedAppsPolicy.access(packageName, _allowed.value, own, windowClass, windowTitle, browsers(), sensitive.list.value)

    fun canBeAllowed(packageName: String): Boolean = AllowedAppsPolicy.canBeAllowed(packageName, own, browsers(), sensitive.list.value)

    @Synchronized
    fun setAllowed(packageName: String, allowed: Boolean) {
        val pkg = packageName.trim().lowercase()
        val next = if (allowed && canBeAllowed(pkg)) _allowed.value + pkg else _allowed.value - pkg
        prefs.edit().putStringSet(KEY, next).apply()
        _allowed.value = next
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(KEY).apply()
        _allowed.value = emptySet()
    }

    /** Se vuelve a preguntar al rato, por si se instaló otro navegador. */
    private fun browsers(): Set<String> {
        cachedBrowsers?.let { (at, found) -> if (SystemClock.elapsedRealtime() - at < BROWSERS_TTL_MS) return found }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        val found = runCatching { packages.queryIntentActivities(web, PackageManager.MATCH_ALL) }.getOrDefault(emptyList())
            .map { it.activityInfo.packageName.lowercase() }.toSet()
        cachedBrowsers = SystemClock.elapsedRealtime() to found
        return found
    }

    private fun read(): Set<String> = AllowedAppsPolicy.normalize(prefs.getStringSet(KEY, emptySet()).orEmpty(), own)

    companion object {
        private const val PREFS = "app_control"
        private const val KEY = "allowed_packages"
        private const val KEY_LEVEL = "confirm_level"
        private const val BROWSERS_TTL_MS = 30_000L

        @Volatile private var instance: AllowedAppsStore? = null

        fun get(context: Context): AllowedAppsStore =
            instance ?: synchronized(this) { instance ?: AllowedAppsStore(context.applicationContext).also { instance = it } }
    }
}
