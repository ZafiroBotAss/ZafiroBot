package com.dremarc.zafiro.data.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.wake.WakeWord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Read-aloud for chat messages with [TextToSpeech]. [speakingId] holds the id of the
 * message currently being read (or null), so the UI can show a stop button.
 */
class TtsController(context: Context, speaker: ((SpeechVoice) -> VoiceSpeaker)? = null) {

    private val speakingIdState = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = speakingIdState.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, String>? = null
    private val voice = SpeechVoice(context)
    private val extraVoice = speaker?.invoke(voice)
    private val main = Handler(Looper.getMainLooper())
    private val focus = SpeechFocus(context)
    private var spokenText = ""
    private var spokenOnline = false
    /** La voz del sistema no arrancó: no hay nada que esperar. */
    private var failed = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        main.post { if (utteranceId == speakingIdState.value) speaking(null) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        main.post { spokenFailed(utteranceId?.substringBefore('#')) }
                    }
                })
                pending?.let { (id, text) ->
                    pending = null
                    speakNow(id, text)
                }
            } else {
                failed = true
                if (pending != null) stop()
            }
        }
    }

    /** Mientras lee, la escucha de «Zafiro» se calla: si no, su propia voz podría despertarla. */
    private fun speaking(id: String?) {
        speakingIdState.value = id
        if (id != null) {
            focus.hold()
            WakeWord.pause(this)
        } else {
            focus.release()
            WakeWord.resume(this)
        }
    }

    fun speak(messageId: Long, text: String) {
        val id = messageId.toString()
        val clean = SpeechText.forSpeech(text, I18n.language)
        if (clean.isBlank()) return
        pending = null
        tts?.stop()
        speaking(id)
        // Un mensaje del chat puede citar correos, mensajes o archivos: cuenta como contenido privado.
        val handled = extraVoice?.speak(
            clean,
            I18n.language,
            private = true,
            onDone = { speaking(null) },
            onFallback = { speakWithSystem(id, clean) },
            onRest = { speakWithSystem(id, it) },
        ) == true
        if (!handled) speakWithSystem(id, clean)
    }

    private fun speakWithSystem(id: String, clean: String) {
        if (failed) return speaking(null)
        if (!ready) {
            pending = id to clean
            return
        }
        speakNow(id, clean)
    }

    fun stop() {
        pending = null
        extraVoice?.stop()
        tts?.stop()
        speaking(null)
    }

    fun shutdown() {
        pending = null
        speaking(null)
        extraVoice?.shutdown()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun speakNow(id: String, text: String, forceOffline: Boolean = false) {
        val engine = tts ?: return speaking(null)
        val online = voice.apply(engine, I18n.language, forceOffline)
        if (online == null) {
            speaking(null)
            return
        }
        speaking(id)
        spokenText = text
        spokenOnline = online
        // Frases cortas con una pausa breve; la primera aún más corta para empezar antes.
        // Solo la última lleva el id del mensaje y marca el final.
        val parts = SpeechText.lead(SpeechText.chunks(text))
        parts.forEachIndexed { index, part ->
            if (index > 0) engine.playSilentUtterance(SpeechText.PAUSE_MS, TextToSpeech.QUEUE_ADD, "$id#gap")
            val partId = if (index == parts.lastIndex) id else "$id#$index"
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (engine.speak(part, mode, null, partId) != TextToSpeech.SUCCESS) {
                engine.stop()
                return speaking(null)
            }
        }
        if (parts.isEmpty()) speaking(null)
    }

    /** Si falla una voz en línea (sin conexión), se repite una vez con una del teléfono. */
    private fun spokenFailed(id: String?) {
        if (id == null || id != speakingIdState.value) return
        if (spokenOnline) speakNow(id, spokenText, forceOffline = true) else speaking(null)
    }
}
