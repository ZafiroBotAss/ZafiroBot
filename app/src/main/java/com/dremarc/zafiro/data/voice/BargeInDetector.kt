package com.dremarc.zafiro.data.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/** Si interrumpir hablando está activado. Desactivado por defecto: primero se prueba con audífonos. */
class BargeInPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    private companion object {
        const val PREFS = "voice"
        const val KEY_ENABLED = "barge_in"
    }
}

/**
 * Escucha el micrófono mientras Zafiro habla y avisa si tú empiezas a hablar (barge-in).
 * Usa la fuente de llamadas (con cancelación de eco del teléfono) y, si existen, el cancelador de
 * eco y el supresor de ruido. Libera el micrófono en [stop] antes de que arranque el reconocedor normal.
 */
class BargeInDetector(
    context: Context,
    private val newGate: () -> BargeInGate = { BargeInGate() },
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var thread: Thread? = null
    private var record: AudioRecord? = null
    private var echo: AcousticEchoCanceler? = null
    private var noise: NoiseSuppressor? = null

    val isRunning: Boolean get() = running

    /** Empieza a escuchar. [onVoice] se llama una vez, en el hilo principal. Devuelve false si no pudo. */
    @SuppressLint("MissingPermission")
    fun start(onVoice: () -> Unit): Boolean {
        stop()
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return false
        val created = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, FRAME_SAMPLES * 2 * 4),
            )
        }.getOrNull() ?: return false
        if (created.state != AudioRecord.STATE_INITIALIZED) {
            created.release()
            return false
        }
        val session = created.audioSessionId
        if (AcousticEchoCanceler.isAvailable()) echo = runCatching { AcousticEchoCanceler.create(session)?.apply { setEnabled(true) } }.getOrNull()
        if (NoiseSuppressor.isAvailable()) noise = runCatching { NoiseSuppressor.create(session)?.apply { setEnabled(true) } }.getOrNull()
        if (runCatching { created.startRecording() }.isFailure || created.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            record = created
            release()
            return false
        }
        record = created
        running = true
        val gate = newGate()
        thread = Thread({ loop(created, gate, onVoice) }, "zafiro-barge-in").apply { start() }
        return true
    }

    private fun loop(source: AudioRecord, gate: BargeInGate, onVoice: () -> Unit) {
        val buffer = ShortArray(FRAME_SAMPLES)
        while (running) {
            val read = source.read(buffer, 0, buffer.size)
            if (read <= 0) {
                if (read < 0) break
                continue
            }
            val frameMs = read * 1000 / SAMPLE_RATE
            if (gate.offer(BargeInGate.levelDb(buffer, read), frameMs)) {
                running = false
                main.post { onVoice() }
                break
            }
        }
    }

    /** Para y suelta el micrófono. Se puede llamar varias veces. */
    fun stop() {
        running = false
        val current = thread
        thread = null
        // stop() desbloquea read(); se espera al hilo para soltar el micrófono antes del reconocedor.
        runCatching { record?.stop() }
        if (current != null && current !== Thread.currentThread()) runCatching { current.join(JOIN_TIMEOUT_MS) }
        release()
    }

    private fun release() {
        runCatching { echo?.release() }
        runCatching { noise?.release() }
        runCatching { record?.release() }
        echo = null
        noise = null
        record = null
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        /** 20 ms de audio por trozo. */
        const val FRAME_SAMPLES = SAMPLE_RATE / 50
        const val JOIN_TIMEOUT_MS = 300L
    }
}
