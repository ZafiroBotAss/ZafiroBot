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
    data object MediaPaused : WakeState
    data object Retrying : WakeState
    data object Suspended : WakeState

    /** El servicio corre, pero Android solo entrega silencio: no puede oírte. */
    data object Muted : WakeState
    data class Failed(val message: String) : WakeState
}

/**
 * Interruptor y estado de la palabra de activación. Apagado por defecto: solo se enciende desde
 * Ajustes. Vive en el mismo proceso que el servicio, así que la pausa es inmediata.
 */
object WakeWord {
    private const val PREFS = "wake_word"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_MEDIA_MODE = "media_mode"

    private val _state = MutableStateFlow<WakeState>(WakeState.Off)
    val state: StateFlow<WakeState> = _state.asStateFlow()

    /** Quién usa ahora la voz o el micrófono. Mientras haya alguien, la escucha los deja libres. */
    private val _pauses = MutableStateFlow<Set<Any>>(emptySet())
    val pauses: StateFlow<Set<Any>> = _pauses.asStateFlow()

    val guard = MediaGuard()

    fun sessionEnded(heardCommand: Boolean) = guard.onSessionEnd(heardCommand, android.os.SystemClock.elapsedRealtime())

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun mediaMode(context: Context): WakeMediaMode {
        val name = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MEDIA_MODE, null)
        return WakeMediaMode.entries.firstOrNull { it.name == name } ?: WakeMediaMode.STRICT
    }

    fun setMediaMode(context: Context, mode: WakeMediaMode) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MEDIA_MODE, mode.name).apply()
    }

    fun hasMic(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Necesita Vosk bajado (Ajustes > Reconocimiento de voz) y el permiso de micrófono. */
    fun canRun(context: Context): Boolean = VoskFiles.ready(context) && hasMic(context)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) start(context) else stop(context)
    }

    /** Arranca el servicio si está activado y se puede. Al abrir la app también devuelve el micrófono que Android quita en segundo plano. */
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

    /** [owner] pausa la escucha hasta su [resume]. Repetirlo no cuenta doble. */
    fun pause(owner: Any) = _pauses.update { it + owner }

    fun resume(owner: Any) = _pauses.update { it - owner }

    internal fun report(state: WakeState) {
        _state.value = state
    }
}
