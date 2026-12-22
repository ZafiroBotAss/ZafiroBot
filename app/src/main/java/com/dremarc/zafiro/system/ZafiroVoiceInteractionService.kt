package com.dremarc.zafiro.system

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService

/** Permite elegir a Zafiro como asistente predeterminado del sistema. No se puede probar con tests unitarios. */
class ZafiroVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        active = this
    }

    override fun onShutdown() {
        if (active === this) active = null
        super.onShutdown()
    }

    companion object {
        /** El sistema lo mantiene vivo solo si Zafiro es el asistente predeterminado. */
        @Volatile
        var active: ZafiroVoiceInteractionService? = null
            private set

        /**
         * Abre el panel como lo haría el botón de asistente. Es la forma que Android permite a un
         * asistente para mostrarse desde segundo plano. Devuelve false si Zafiro no es el asistente.
         */
        fun showFromWakeWord(): Boolean {
            val service = active ?: return false
            return runCatching {
                service.showSession(Bundle().apply { putBoolean(AssistantEntry.EXTRA_HANDS_FREE, true) }, 0)
                true
            }.getOrDefault(false)
        }
    }
}

class ZafiroVoiceSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = ZafiroVoiceSession(this)
}

/** Al invocar al asistente abre el panel de voz compacto y cierra la sesión. */
class ZafiroVoiceSession(private val service: VoiceInteractionSessionService) : VoiceInteractionSession(service) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val handsFree = args?.getBoolean(AssistantEntry.EXTRA_HANDS_FREE, false) == true
        startAssistantActivity(AssistantEntry.openVoiceIntent(service, handsFree))
        finish()
    }
}

/**
 * Obligatorio en la declaración del rol de asistente en algunas versiones. No transcribe nada:
 * responde siempre con error; el reconocimiento real lo hace el SpeechRecognizer del sistema.
 */
class ZafiroRecognitionStub : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        runCatching { listener?.error(android.speech.SpeechRecognizer.ERROR_CLIENT) }
    }

    override fun onCancel(listener: Callback?) = Unit
    override fun onStopListening(listener: Callback?) = Unit
}
