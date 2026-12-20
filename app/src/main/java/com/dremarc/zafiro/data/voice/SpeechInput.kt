package com.dremarc.zafiro.data.voice

import com.dremarc.zafiro.i18n.tr
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Thin wrapper over Android's [SpeechRecognizer]. Must be used from the main thread.
 * The caller is responsible for requesting RECORD_AUDIO before calling [start].
 */
class SpeechInput(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private var finishedCallback: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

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
        val created = SpeechRecognizer.createSpeechRecognizer(context)
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.firstResult()?.let(onPartialText)
            }

            override fun onResults(results: Bundle?) {
                results?.firstResult()?.let(onFinalText)
                release()
                onFinished()
            }

            override fun onError(error: Int) {
                onFailure(errorMessage(error))
                release()
                onFinished()
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer = created
        created.startListening(intent)
    }

    /** Pide el resultado final al reconocedor; se libera solo al llegar onResults/onError (o tras un plazo). */
    fun stop() {
        val current = recognizer ?: return
        current.stopListening()
        handler.postDelayed({
            if (recognizer === current) {
                release()
                finishedCallback?.invoke()
            }
        }, STOP_GRACE_MS)
    }

    fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    private companion object {
        const val STOP_GRACE_MS = 4000L
    }

    private fun Bundle.firstResult(): String? =
        getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    private fun errorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> tr("No se detectó voz")
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> tr("Sin conexión para el reconocimiento de voz")
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> tr("Permiso de micrófono denegado")
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> tr("El reconocedor de voz está ocupado")
        else -> tr("Error de reconocimiento de voz ({0})", error)
    }
}
