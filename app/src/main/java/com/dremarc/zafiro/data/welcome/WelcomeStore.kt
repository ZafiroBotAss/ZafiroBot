package com.dremarc.zafiro.data.welcome

import android.content.Context
import com.dremarc.zafiro.domain.welcome.WelcomeProgress
import com.dremarc.zafiro.domain.welcome.WelcomeState
import com.dremarc.zafiro.domain.welcome.WelcomeTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Guarda el avance de la lista de bienvenida en preferencias normales (no hay secretos).
 * La primera vez decide si la lista se activa: solo en una instalación nueva, no al actualizar.
 */
class WelcomeStore(context: Context) : WelcomeProgress {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load(context))
    override val state: StateFlow<WelcomeState> = _state.asStateFlow()

    @Synchronized
    override fun complete(task: WelcomeTask) {
        val next = _state.value.complete(task)
        if (next === _state.value) return
        _state.value = next
        prefs.edit().putString(KEY_DONE, next.encodeDone()).apply()
    }

    /** Vuelve a mostrar la lista (para probarla). No hay botón todavía: se llama desde código. */
    @Synchronized
    fun restart() {
        _state.value = WelcomeState(active = true)
        prefs.edit().putBoolean(KEY_ACTIVE, true).putString(KEY_DONE, "").apply()
    }

    private fun load(context: Context): WelcomeState {
        if (!prefs.contains(KEY_ACTIVE)) {
            val active = freshInstall(context)
            prefs.edit().putBoolean(KEY_ACTIVE, active).apply()
        }
        return WelcomeState(
            active = prefs.getBoolean(KEY_ACTIVE, false),
            done = WelcomeState.decodeDone(prefs.getString(KEY_DONE, "")),
        )
    }

    private fun freshInstall(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        WelcomeState.isFreshInstall(info.firstInstallTime, info.lastUpdateTime)
    }.getOrDefault(false)

    private companion object {
        const val FILE = "welcome"
        const val KEY_ACTIVE = "active"
        const val KEY_DONE = "done"
    }
}
