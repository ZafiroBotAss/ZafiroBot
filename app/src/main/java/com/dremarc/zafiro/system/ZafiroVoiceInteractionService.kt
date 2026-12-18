package com.dremarc.zafiro.system

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService

/** Permite elegir a Zafiro como asistente predeterminado del sistema. No se puede probar con tests unitarios. */
class ZafiroVoiceInteractionService : VoiceInteractionService()

class ZafiroVoiceSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = ZafiroVoiceSession(this)
}

/** Al invocar al asistente abre Zafiro en la pantalla de voz y cierra la sesión. */
class ZafiroVoiceSession(private val service: VoiceInteractionSessionService) : VoiceInteractionSession(service) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        startAssistantActivity(AssistantEntry.openVoiceIntent(service))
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
