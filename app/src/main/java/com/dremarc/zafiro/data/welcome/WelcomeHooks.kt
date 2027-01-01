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
}
