package com.dremarc.zafiro.data.welcome

import android.content.Context
import com.dremarc.zafiro.domain.welcome.WelcomeProgress
import com.dremarc.zafiro.domain.welcome.WelcomeStart
import com.dremarc.zafiro.domain.welcome.WelcomeState
import com.dremarc.zafiro.domain.welcome.WelcomeStep
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Señales baratas (solo existencia de ficheros) de que esta persona ya usaba la app. */
data class WelcomeSignals(
    val hasChats: Boolean,
    val hasPending: Boolean,
    val hasSavedSettings: Boolean,
    val isFreshInstall: Boolean,
)

/** Estado inicial: lo guardado si existe; si no, decide con [WelcomeStart.shouldCountAsSeen]. Puro. */
fun initialWelcomeState(stored: String?, signals: () -> WelcomeSignals): WelcomeState {
    if (stored != null) return WelcomeState.decode(stored)
    val s = signals()
    val seen = WelcomeStart.shouldCountAsSeen(s.hasChats, s.hasPending, s.hasSavedSettings, s.isFreshInstall)
    // Quien ya usaba la app: vista y sin lista. Instalación nueva: se mostrará la bienvenida.
    return WelcomeState(welcomeSeen = seen, listShown = false)
}

/**
 * Guarda el avance de la guía en preferencias normales «welcome» (sin secretos).
 * Crear esta clase ANTES de abrir la base de datos y los ajustes: mira si sus ficheros ya existían.
 */
class WelcomeStore(context: Context) : WelcomeProgress {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load(context.applicationContext))
    override val state: StateFlow<WelcomeState> = _state.asStateFlow()

    override fun complete(step: WelcomeStep) = update { it.complete(step) }

    override fun markWelcomeSeen(showList: Boolean) = update { it.markWelcomeSeen(showList) }

    override fun dismissList() = update { it.dismissList() }

    override fun restart() = update { it.restart() }

    override fun finishedCardSeen() = update { it.finishedCardSeen() }

    @Synchronized
    private fun update(change: (WelcomeState) -> WelcomeState) {
        val next = change(_state.value)
        if (next == _state.value) return
        _state.value = next
        prefs.edit().putString(KEY_STATE, next.encode()).apply()
    }

    private fun load(context: Context): WelcomeState {
        val stored = prefs.getString(KEY_STATE, null)
        val state = initialWelcomeState(stored) { signals(context) }
        if (stored == null) prefs.edit().putString(KEY_STATE, state.encode()).apply()
        return state
    }

    private fun signals(context: Context) = WelcomeSignals(
        hasChats = context.getDatabasePath(DB_FILE).exists(),
        hasPending = File(context.filesDir, "reminders/tasks.json").exists(),
        hasSavedSettings = File(context.applicationInfo.dataDir, "shared_prefs/$SECURE_PREFS.xml").exists(),
        isFreshInstall = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            WelcomeStart.isFreshInstall(info.firstInstallTime, info.lastUpdateTime)
        }.getOrDefault(false),
    )

    private companion object {
        const val FILE = "welcome"
        const val KEY_STATE = "state"
        const val DB_FILE = "zafiro.db"
        const val SECURE_PREFS = "zafiro_secure_prefs"
    }
}
