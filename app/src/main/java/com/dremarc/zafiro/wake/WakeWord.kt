package com.dremarc.zafiro.wake

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.data.voice.VoskFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Estado de la escucha de «Zafiro», para Ajustes y la notificación. */
sealed interface WakeState {
    data object Off : WakeState
    data object Loading : WakeState
    data object Listening : WakeState
    data object Paused : WakeState
    data class Failed(val message: String) : WakeState
}

/**
 * Interruptor y estado de la palabra de activación. Apagado por defecto: solo se enciende desde
 * Ajustes. Vive en el mismo proceso que el servicio, así que la pausa es inmediata.
 */
object WakeWord {
    private const val PREFS = "wake_word"
    private const val KEY_ENABLED = "enabled"

    private val _state = MutableStateFlow<WakeState>(WakeState.Off)
    val state: StateFlow<WakeState> = _state.asStateFlow()

    private val _pauses = MutableStateFlow<Set<WakePause>>(emptySet())
    val pauses: StateFlow<Set<WakePause>> = _pauses.asStateFlow()

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun hasMic(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Necesita Vosk bajado (Ajustes > Reconocimiento de voz) y el permiso de micrófono. */
    fun canRun(context: Context): Boolean = VoskFiles.ready(context) && hasMic(context)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) start(context) else stop(context)
    }

    /** Arranca el servicio si está activado y se puede. Lo usan Ajustes y el arranque del teléfono. */
    fun startIfEnabled(context: Context) {
        if (isEnabled(context) && canRun(context)) start(context)
    }

    private fun start(context: Context) {
        if (!canRun(context)) return
        ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
    }

    private fun stop(context: Context) {
        context.stopService(Intent(context, WakeWordService::class.java))
        _state.value = WakeState.Off
    }

    fun pause(reason: WakePause) = _pauses.update { it + reason }

    fun resume(reason: WakePause) = _pauses.update { it - reason }

    internal fun report(state: WakeState) {
        _state.value = state
    }
}
