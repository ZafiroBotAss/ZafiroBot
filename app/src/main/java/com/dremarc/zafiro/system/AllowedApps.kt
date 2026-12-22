package com.dremarc.zafiro.system

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Si Zafiro puede tocar una app: está en la lista, falta añadirla o nunca se puede. */
enum class AppAccess { ALLOWED, NOT_IN_LIST, BLOCKED, NO_APP }

/**
 * Lista de apps que el usuario deja controlar. Vacía por defecto. Las apps que bloquea
 * [ScreenActionPolicy] (bancos, contraseñas, datos personales de Google, ajustes de seguridad,
 * el propio Zafiro) nunca entran, aunque se guarden a mano.
 */
object AllowedAppsPolicy {

    fun canBeAllowed(packageName: String?, ownPackage: String? = null): Boolean {
        val pkg = packageName?.trim()?.lowercase()
        return !pkg.isNullOrEmpty() && ScreenActionPolicy.blockReason(pkg, ownPackage = ownPackage) == null
    }

    fun normalize(packages: Collection<String>, ownPackage: String? = null): Set<String> =
        packages.map { it.trim().lowercase() }.filter { canBeAllowed(it, ownPackage) }.toSet()

    fun access(
        packageName: String?,
        allowed: Set<String>,
        ownPackage: String? = null,
        windowClass: String? = null,
        windowTitle: String? = null,
    ): AppAccess {
        val pkg = packageName?.trim()?.lowercase()
        if (pkg.isNullOrEmpty()) return AppAccess.NO_APP
        if (ScreenActionPolicy.blockReason(pkg, windowClass, windowTitle, ownPackage) != null) return AppAccess.BLOCKED
        return if (pkg in normalize(allowed, ownPackage)) AppAccess.ALLOWED else AppAccess.NOT_IN_LIST
    }
}

/** Guarda la lista en el teléfono (solo nombres de paquete; nada de lo que hay en pantalla). */
class AllowedAppsStore private constructor(context: Context) {
    private val own = context.packageName
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _allowed = MutableStateFlow(read())
    val allowed: StateFlow<Set<String>> = _allowed.asStateFlow()

    fun access(packageName: String?, windowClass: String? = null, windowTitle: String? = null): AppAccess =
        AllowedAppsPolicy.access(packageName, _allowed.value, own, windowClass, windowTitle)

    fun canBeAllowed(packageName: String): Boolean = AllowedAppsPolicy.canBeAllowed(packageName, own)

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

    private fun read(): Set<String> = AllowedAppsPolicy.normalize(prefs.getStringSet(KEY, emptySet()).orEmpty(), own)

    companion object {
        private const val PREFS = "app_control"
        private const val KEY = "allowed_packages"

        @Volatile private var instance: AllowedAppsStore? = null

        fun get(context: Context): AllowedAppsStore =
            instance ?: synchronized(this) { instance ?: AllowedAppsStore(context.applicationContext).also { instance = it } }
    }
}
