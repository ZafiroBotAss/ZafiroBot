package com.dremarc.zafiro.data.voice

import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Claves de los proveedores de voz. No es data class para que no se impriman. */
class CloudKeys(val gemini: List<String>, val elevenLabs: String) {
    fun of(engine: TtsEngine): List<String> = when (engine) {
        TtsEngine.SYSTEM -> emptyList()
        TtsEngine.GEMINI -> gemini
        TtsEngine.ELEVENLABS -> listOf(elevenLabs)
    }.filter { it.isNotBlank() }
}

/**
 * Lee un texto con la voz en la nube elegida. No registra nada ni guarda el audio en disco.
 * Se usa desde el hilo principal.
 */
class CloudSpeaker(private val voice: SpeechVoice, private val keys: () -> CloudKeys) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var job: Job? = null
    private var player: MediaPlayer? = null

    /**
     * Devuelve false, sin enviar nada, si toca usar la voz del teléfono. Si devuelve true llama a
     * [onDone] al terminar o a [onFallback] si falla; tras [stop] no llama a ninguno.
     */
    fun speak(text: String, language: String, private: Boolean, onDone: () -> Unit, onFallback: () -> Unit): Boolean {
        stop()
        val chosen = voice.engine
        if (chosen == TtsEngine.SYSTEM) return false
        val available = keys().of(chosen)
        val engine = CloudTts.route(
            chosen, private, voice.cloudPrivate, available.isNotEmpty(), voice.networkAvailable(), text.length,
        )
        val provider = CloudTts.provider(engine) ?: return false
        val voiceId = voice.cloudVoice(engine)
        job = scope.launch {
            val audio = withTimeoutOrNull(TIMEOUT_MS) {
                fetch(provider, available) { provider.request(text, voiceId, language, it) }
            }
            ensureActive()
            if (audio == null || !play(audio, onDone, onFallback)) onFallback()
        }
        return true
    }

    fun stop() {
        job?.cancel()
        job = null
        release()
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

    private fun play(audio: ByteArray, onDone: () -> Unit, onFallback: () -> Unit): Boolean = runCatching {
        val rate = voice.rate
        val created = MediaPlayer()
        player = created
        created.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        created.setDataSource(BytesSource(audio))
        created.setOnPreparedListener {
            // Fijar la velocidad puede fallar en algún aparato: se lee entonces a velocidad normal.
            runCatching { it.playbackParams = it.playbackParams.setSpeed(rate) }
            runCatching { it.start() }.onFailure {
                release()
                onFallback()
            }
        }
        created.setOnCompletionListener {
            release()
            onDone()
        }
        created.setOnErrorListener { _, _, _ ->
            release()
            onFallback()
            true
        }
        created.prepareAsync()
    }.onFailure { release() }.isSuccess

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
        val ROTATE = setOf(401, 402, 403, 429)
        val CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .build()
        }
    }
}
