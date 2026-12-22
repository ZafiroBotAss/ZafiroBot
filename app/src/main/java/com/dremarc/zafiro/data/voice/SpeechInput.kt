package com.dremarc.zafiro.data.voice

import com.dremarc.zafiro.i18n.tr
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Dictado: escucha una frase con el motor elegido en Ajustes (sistema, teléfono sin conexión o
 * Vosk) y cae al del sistema si el elegido falla. Debe usarse desde el hilo principal.
 * The caller is responsible for requesting RECORD_AUDIO before calling [start].
 */
class SpeechInput(private val context: Context) {

    private var session: SpeechSession? = null
    private var finishedCallback: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())

    fun isAvailable(): Boolean = SpeechEngines.available(context)

    fun start(
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onFailure: (String) -> Unit,
        onFinished: () -> Unit,
    ) {
        release()
        finishedCallback = onFinished
        if (!isAvailable()) {
            onFailure(tr("Reconocimiento de voz no disponible en este dispositivo"))
            onFinished()
            return
        }
        session = SpeechEngines.start(
            context,
            SpeechRequest(languageTag = Locale.getDefault().toLanguageTag()),
            object : SpeechCallbacks {
                override fun onPartial(text: String) = onPartialText(text)

                override fun onFinal(text: String?) {
                    text?.let { onFinalText(TranscriptStore.get(context).dictation(it)) }
                    release()
                    onFinished()
                }

                override fun onError(code: Int) {
                    onFailure(errorMessage(code))
                    release()
                    onFinished()
                }
            },
        )
    }

    /** Pide el resultado final al reconocedor; se libera solo al llegar el texto o un error (o tras un plazo). */
    fun stop() {
        val current = session ?: return
        current.stop()
        handler.postDelayed({
            if (session === current) {
                release()
                finishedCallback?.invoke()
            }
        }, STOP_GRACE_MS)
    }

    fun release() {
        session?.release()
        session = null
    }

    private companion object {
        const val STOP_GRACE_MS = 4000L
    }

    private fun errorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> tr("No se detectó voz")
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> tr("Sin conexión para el reconocimiento de voz")
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> tr("Permiso de micrófono denegado")
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> tr("El reconocedor de voz está ocupado")
        else -> tr("Error de reconocimiento de voz ({0})", error)
    }
}
