package com.dremarc.zafiro.system

import android.content.Context
import android.content.Intent
import com.dremarc.zafiro.MainActivity

/** Punto de entrada compartido: la sesión del asistente abre la app directamente en la pantalla de voz. */
object AssistantEntry {
    const val EXTRA_OPEN_VOICE = "open_voice"

    fun openVoiceIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_VOICE, true)

    /** Verdadero si el intent pide la pantalla de voz (extra propio o ACTION_ASSIST del sistema). */
    fun isVoiceRequest(intent: Intent?): Boolean =
        intent != null && (intent.getBooleanExtra(EXTRA_OPEN_VOICE, false) || intent.action == Intent.ACTION_ASSIST)
}
