package com.dremarc.zafiro.system

import android.content.Context
import android.content.Intent

/** Punto de entrada compartido: la sesión del asistente abre el panel de voz compacto sobre la pantalla actual. */
object AssistantEntry {
    const val EXTRA_OPEN_VOICE = "open_voice"

    /** Abierto al decir «Zafiro»: conversación manos libres que se cierra sola tras 5 s sin voz. */
    const val EXTRA_HANDS_FREE = "hands_free"

    const val EXTRA_RESUME = "resume_pending"

    fun openVoiceIntent(context: Context, handsFree: Boolean = false): Intent =
        Intent(context, VoicePanelActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_VOICE, true)
            .putExtra(EXTRA_HANDS_FREE, handsFree)

    /** Verdadero si el intent pide la pantalla de voz (extra propio o ACTION_ASSIST del sistema). */
    fun isVoiceRequest(intent: Intent?): Boolean =
        intent != null && (intent.getBooleanExtra(EXTRA_OPEN_VOICE, false) || intent.action == Intent.ACTION_ASSIST)
}
