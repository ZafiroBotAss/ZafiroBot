package com.dremarc.zafiro.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log

/**
 * Foco de audio mientras habla el asistente: la música baja un poco y vuelve al soltarlo.
 * Usar desde el hilo principal.
 */
class SpeechFocus(context: Context) {
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(ATTRIBUTES)
        .build()
    private var held = false

    fun hold() {
        if (held) return
        held = runCatching { audio?.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }.getOrDefault(false)
    }

    fun release() {
        if (!held) return
        held = false
        runCatching { audio?.abandonAudioFocusRequest(request) }
    }

    companion object {
        /** Voz del asistente: así la trata el sistema (volumen, ducking, Bluetooth). */
        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}

/**
 * Tiempos de una respuesta en logcat con la etiqueta [TAG]: enviar, primer token, primera frase y
 * voz empieza. Solo nombres de evento y milisegundos, nunca texto del usuario. Apagado por defecto en release.
 */
object VoiceTiming {
    const val TAG = "ZafiroTiming"

    @Volatile var enabled = false
    private var start = 0L
    private val marked = HashSet<String>()

    @Synchronized
    fun start() {
        if (!enabled) return
        start = SystemClock.elapsedRealtime()
        marked.clear()
        runCatching { Log.d(TAG, "send +0 ms") }
    }

    /** Marca [event] una sola vez por respuesta. */
    @Synchronized
    fun once(event: String) {
        if (!enabled || start == 0L || !marked.add(event)) return
        runCatching { Log.d(TAG, "$event +${SystemClock.elapsedRealtime() - start} ms") }
    }
}
