package com.dremarc.zafiro.system

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lista de apps sensibles, guardada en el teléfono (solo nombres de paquete). La primera vez se rellena
 * una sola vez con las apps detectadas ([SensitiveAppsPolicy.defaultsFrom]), fuera del hilo principal;
 * después el usuario añade o quita lo que quiera. Mismo patrón y mismas garantías de hilos que [AllowedAppsStore].
 */
class SensitiveAppsStore private constructor(context: Context) {
    private val app = context.applicationContext
    private val own = app.packageName
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _list = MutableStateFlow(read())
    val list: StateFlow<Set<String>> = _list.asStateFlow()
    private val _seeded = MutableStateFlow(prefs.getBoolean(KEY_INITIALIZED, false))

    /** false hasta que se hizo la lista inicial; mientras, se bloquea también lo que reconoce la política de finanzas. */
    val seeded: StateFlow<Boolean> = _seeded.asStateFlow()

    init {
        if (!_seeded.value) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { seed(InstalledApps(app).list()) } }
        }
    }

    fun isSensitive(packageName: String?): Boolean = SensitiveAppsPolicy.isSensitive(packageName, _list.value)

    /** Decisión completa para el primer plano [foregroundPkg]; ver [SensitiveAppsPolicy.shouldBlock]. */
    fun shouldBlock(foregroundPkg: String?, flag: Boolean = false): Boolean =
        SensitiveAppsPolicy.shouldBlock(foregroundPkg, _list.value, flag, _seeded.value)

    fun shouldIgnoreNotification(packageName: String?): Boolean =
        SensitiveAppsPolicy.shouldIgnoreNotification(packageName, _list.value, _seeded.value)

    @Synchronized
    fun add(packageName: String) {
        val pkg = SensitiveAppsPolicy.normalize(packageName)
        if (pkg.isEmpty()) return
        save(_list.value + pkg)
    }

    @Synchronized
    fun remove(packageName: String) {
        val pkg = SensitiveAppsPolicy.normalize(packageName)
        save(_list.value - pkg)
    }

    /** Vuelve a las apps detectadas; la consulta a las apps instaladas se hace fuera del hilo principal. */
    suspend fun resetToDetected() {
        val installed = withContext(Dispatchers.IO) { runCatching { InstalledApps(app).list() }.getOrDefault(emptyList()) }
        replaceWithDetected(installed)
    }

    @Synchronized
    private fun replaceWithDetected(installed: List<AppEntry>) {
        prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
        _seeded.value = true
        save(SensitiveAppsPolicy.defaultsFrom(installed, own))
    }

    @Synchronized
    private fun seed(installed: List<AppEntry>) {
        val next = SensitiveAppsPolicy.seedPlan(prefs.getBoolean(KEY_INITIALIZED, false), _list.value, installed, own) ?: return
        prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
        _seeded.value = true
        save(next)
    }

    private fun save(next: Set<String>) {
        prefs.edit().putStringSet(KEY, next).apply()
        _list.value = next
    }

    private fun read(): Set<String> =
        prefs.getStringSet(KEY, emptySet()).orEmpty().map(SensitiveAppsPolicy::normalize).filter { it.isNotEmpty() }.toSet()

    companion object {
        private const val PREFS = "sensitive_apps"
        private const val KEY = "packages"
        private const val KEY_INITIALIZED = "initialized"

        @Volatile private var instance: SensitiveAppsStore? = null

        fun get(context: Context): SensitiveAppsStore =
            instance ?: synchronized(this) { instance ?: SensitiveAppsStore(context.applicationContext).also { instance = it } }
    }
}
