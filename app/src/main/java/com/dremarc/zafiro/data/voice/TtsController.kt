package com.dremarc.zafiro.data.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.dremarc.zafiro.i18n.I18n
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
    private var spokenText = ""
    private var spokenOnline = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        speakingIdState.value = null
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        main.post { spokenFailed(utteranceId) }
                    }
                })
                pending?.let { (id, text) ->
                    pending = null
                    speakNow(id, text)
                }
            }
        }
    }

    fun speak(messageId: Long, text: String) {
        val id = messageId.toString()
        val clean = stripMarkdown(text)
        if (clean.isBlank()) return
        pending = null
        tts?.stop()
        speakingIdState.value = id
        // Un mensaje del chat puede citar correos, mensajes o archivos: cuenta como contenido privado.
        val handled = extraVoice?.speak(
            clean,
            I18n.language,
            private = true,
            onDone = { speakingIdState.value = null },
            onFallback = { speakWithSystem(id, clean) },
        ) == true
        if (!handled) speakWithSystem(id, clean)
    }

    private fun speakWithSystem(id: String, clean: String) {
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
        speakingIdState.value = null
    }

    fun shutdown() {
        extraVoice?.shutdown()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun speakNow(id: String, text: String, forceOffline: Boolean = false) {
        val engine = tts ?: return
        val online = voice.apply(engine, I18n.language, forceOffline)
        if (online == null) {
            speakingIdState.value = null
            return
        }
        speakingIdState.value = id
        spokenText = text
        spokenOnline = online
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    /** Si falla una voz en línea (sin conexión), se repite una vez con una del teléfono. */
    private fun spokenFailed(id: String?) {
        if (id == null || id != speakingIdState.value) return
        if (spokenOnline) speakNow(id, spokenText, forceOffline = true) else speakingIdState.value = null
    }

    /** Removes the most common markdown symbols so the engine does not read them aloud. */
    private fun stripMarkdown(text: String): String =
        text.replace(Regex("[*_`#>]+"), "").replace(Regex("\\s+"), " ").trim()
}
