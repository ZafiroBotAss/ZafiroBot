package com.dremarc.zafiro.data.voice

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Claves de los proveedores de voz. No es data class para que no se impriman. */
class CloudKeys(val gemini: List<String>, val elevenLabs: String) {
    fun of(engine: TtsEngine): List<String> = when (engine) {
        TtsEngine.SYSTEM, TtsEngine.LOCAL -> emptyList()
        TtsEngine.GEMINI -> gemini
        TtsEngine.ELEVENLABS -> listOf(elevenLabs)
    }.filter { it.isNotBlank() }
}

/**
 * Lee un texto con la voz elegida que no sea la del teléfono: en la nube o el complemento local.
 * No registra nada ni guarda el audio en disco (solo «Listo.» se recuerda en memoria). Se usa desde el hilo principal.
 */
class VoiceSpeaker(
    context: Context,
    private val voice: SpeechVoice,
    private val addon: VoiceAddon,
    private val keys: () -> CloudKeys,
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var local: TextToSpeech? = null
    private var localReady = false
    private var onLocalReady: (() -> Unit)? = null
    /** Cambia al parar o terminar, para ignorar avisos de una lectura anterior. */
    private var turn = 0
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var job: Job? = null
    private var player: MediaPlayer? = null

    /**
     * Devuelve false, sin enviar nada, si toca usar la voz del teléfono. Si devuelve true llama a
     * [onDone] al terminar o a [onFallback] si falla; tras [stop] no llama a ninguno.
     */
    fun speak(
        text: String,
        language: String,
        private: Boolean,
        onDone: () -> Unit,
        onFallback: () -> Unit,
        waitMs: Long = TIMEOUT_MS,
        onStart: () -> Unit = {},
        onRest: ((String) -> Unit)? = null,
        onProgress: ((Int, Int) -> Unit)? = null,
    ): Boolean {
        stop()
        val chosen = voice.engine
        if (chosen == TtsEngine.SYSTEM) return false
        // Sin conexión: el contenido privado no sale del teléfono y no necesita permiso aparte.
        if (chosen == TtsEngine.LOCAL) return speakLocal(text, language, onDone, onFallback, onStart)
        val available = keys().of(chosen)
        val engine = CloudTts.route(
            chosen, private, voice.cloudPrivate, available.isNotEmpty(), voice.networkAvailable(), text.length,
        )
        val provider = CloudTts.provider(engine) ?: return false
        val voiceId = voice.cloudVoice(engine)
        val sentences = CloudSentences.split(text)
        val total = sentences.sumOf { it.length }
        val ends = sentences.runningFold(0) { sum, item -> sum + item.length }.drop(1)
        job = scope.launch {
            val result = SentencePipeline(
                sentences,
                waitMs,
                fetch = { sentence ->
                    val clip = ClipKey(engine, voiceId, language)
                    CLIPS.get(clip, sentence)
                        ?: fetch(provider, available) { provider.request(sentence, voiceId, language, it) }
                            ?.also { CLIPS.put(clip, sentence, it) }
                },
                play = { index, audio ->
                    playAudio(audio) {
                        if (index == 0) onStart()
                        onProgress?.invoke(ends[index], total)
                    }
                },
            ).run()
            ensureActive()
            when (result) {
                PipelineResult.Done -> onDone()
                is PipelineResult.Failed ->
                    if (result.index == 0 || onRest == null) onFallback()
                    else onRest(sentences.drop(result.index).joinToString(" "))
            }
        }
        return true
    }

    fun stop() {
        turn++
        onLocalReady = null
        local?.stop()
        job?.cancel()
        job = null
        release()
    }

    fun shutdown() {
        stop()
        releaseLocal()
    }

    private fun speakLocal(text: String, language: String, onDone: () -> Unit, onFallback: () -> Unit, onBegin: () -> Unit): Boolean {
        if (!VoiceAddonSpec.canRead(addon.installed(), language, text.length, addon.maxLength)) return false
        val current = ++turn
        fun finish(ok: Boolean) {
            if (current != turn) return
            turn++
            onLocalReady = null
            job?.cancel()
            if (ok) return onDone()
            releaseLocal()
            onFallback()
        }
        // Si el motor no llega a empezar a sonar, no se espera para siempre.
        job = scope.launch {
            delay(LOCAL_TIMEOUT_MS)
            finish(false)
        }
        fun say() {
            val tts = local ?: return finish(false)
            val started = runCatching {
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        main.post {
                            if (current != turn) return@post
                            job?.cancel()
                            onBegin()
                        }
                    }
                    override fun onDone(utteranceId: String?) {
                        main.post { finish(true) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        main.post { finish(false) }
                    }
                })
                runCatching { tts.setAudioAttributes(SpeechFocus.ATTRIBUTES) }
                val available = tts.setLanguage(Locale("es", "MX")) >= TextToSpeech.LANG_AVAILABLE
                // Si Android cambiara de motor por su cuenta, una voz en línea no se acepta.
                val offline = tts.voice?.isNetworkConnectionRequired != true
                tts.setSpeechRate(voice.rate)
                tts.setPitch(voice.pitch)
                available && offline &&
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zafiro-local-$current") == TextToSpeech.SUCCESS
            }.getOrDefault(false)
            if (!started) finish(false)
        }
        if (localReady) {
            say()
        } else {
            onLocalReady = { if (localReady) say() else finish(false) }
            if (local == null) createLocal()
        }
        return true
    }

    private fun createLocal() {
        var created: TextToSpeech? = null
        created = TextToSpeech(app, { status ->
            main.post {
                // Un aviso de un motor ya liberado no cuenta.
                if (local !== created) return@post
                localReady = status == TextToSpeech.SUCCESS
                val waiting = onLocalReady
                onLocalReady = null
                waiting?.invoke()
                if (!localReady) releaseLocal()
            }
        }, VoiceAddonSpec.PACKAGE)
        local = created
    }

    private fun releaseLocal() {
        local?.shutdown()
        local = null
        localReady = false
    }

    /** Prueba la siguiente clave solo si la anterior está rechazada o sin cuota. */
    private suspend fun fetch(provider: CloudTtsProvider, keys: List<String>, request: (String) -> Request): ByteArray? {
        for (key in keys) {
            val call = runCatching { CLIENT.newCall(request(key)) }.getOrNull() ?: return null
            val (code, body) = call.await() ?: return null
            if (body != null) return provider.audio(body)
            if (code !in ROTATE) return null
        }
        return null
    }

    private suspend fun Call.await(): Pair<Int, ByteArray?>? = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resume(null)

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use { it.code to if (it.isSuccessful) it.body?.bytes() else null }
                }.getOrNull()
                continuation.resume(result)
            }
        })
    }

    private suspend fun playAudio(audio: ByteArray, onStart: () -> Unit): Boolean =
        suspendCancellableCoroutine { continuation ->
            fun end(ok: Boolean) {
                release()
                if (continuation.isActive) continuation.resume(ok)
            }
            val rate = voice.rate
            val started = runCatching {
                val created = MediaPlayer()
                player = created
                created.setAudioAttributes(SpeechFocus.ATTRIBUTES)
                created.setDataSource(BytesSource(audio))
                created.setOnPreparedListener {
                    runCatching { it.playbackParams = it.playbackParams.setSpeed(rate) }
                    if (runCatching { it.start() }.isSuccess) onStart() else end(false)
                }
                created.setOnCompletionListener { end(true) }
                created.setOnErrorListener { _, _, _ ->
                    end(false)
                    true
                }
                created.prepareAsync()
            }.isSuccess
            if (!started) end(false)
        }

    private fun release() {
        player?.release()
        player = null
    }

    private class BytesSource(private val data: ByteArray) : MediaDataSource() {
        override fun getSize(): Long = data.size.toLong()

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= data.size) return -1
            val count = minOf(size, data.size - position.toInt())
            data.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
            return count
        }

        override fun close() {}
    }

    private companion object {
        const val TIMEOUT_MS = 8_000L
        const val LOCAL_TIMEOUT_MS = 12_000L
        val ROTATE = setOf(401, 402, 403, 429)
        /** Solo «Listo.», en memoria y de todo el proceso: cada lectura crea un VoiceSpeaker nuevo. */
        val CLIPS = FixedClipCache()
        val CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .build()
        }
    }
}
