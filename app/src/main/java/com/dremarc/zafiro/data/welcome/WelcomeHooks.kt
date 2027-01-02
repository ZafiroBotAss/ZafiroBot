package com.dremarc.zafiro.data.welcome

import com.dremarc.zafiro.domain.welcome.WelcomeStep
import com.dremarc.zafiro.voice.VoiceCommand

/** Decisiones puras de qué paso de la guía marca una orden de voz que terminó. */
object WelcomeHooks {
    /**
     * «Termina bien» = ok y una ACCIÓN (no una respuesta suelta ni una frase sin entender).
     * Hablada: marca SPEAK. Escrita: solo OpenApp marca TYPE_APP; una orden escrita nunca marca SPEAK.
     */
    fun stepFor(ok: Boolean, command: VoiceCommand?, typed: Boolean): WelcomeStep? {
        if (!ok || command == null || command is VoiceCommand.Reply || command is VoiceCommand.Unknown) return null
        return when {
            !typed -> WelcomeStep.SPEAK
            command is VoiceCommand.OpenApp -> WelcomeStep.TYPE_APP
            else -> null
        }
    }

    /**
     * Cuando una orden termina mal: qué paso de la guía muestra el porqué (y con qué texto). Solo describe el fallo,
     * nunca marca el paso. Una orden escrita «abre …» que falla habla de la app; una hablada, de que no se oyó bien;
     * un recordatorio que falla, del permiso de notificaciones.
     */
    fun failureFor(ok: Boolean, command: VoiceCommand?, typed: Boolean): Pair<WelcomeStep, String>? {
        if (ok || command == null || command is VoiceCommand.Reply) return null
        return when {
            command is VoiceCommand.AddReminder -> WelcomeStep.REMINDER to com.dremarc.zafiro.domain.welcome.WelcomeTexts.FAIL_REMINDER
            typed && command is VoiceCommand.OpenApp -> WelcomeStep.TYPE_APP to com.dremarc.zafiro.domain.welcome.WelcomeTexts.FAIL_TYPE_APP
            !typed -> WelcomeStep.SPEAK to com.dremarc.zafiro.domain.welcome.WelcomeTexts.FAIL_SPEAK
            else -> null
        }
    }
}
