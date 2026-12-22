package com.dremarc.zafiro.data.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import com.dremarc.zafiro.wake.WakeWord
import android.media.audiofx.NoiseSuppressor

/**
 * Supresor de ruido y, si se pide, cancelador de eco sobre una grabación. Nunca control automático
 * de ganancia: sube las voces lejanas. [release] siempre, al soltar el micrófono.
 */
class MicEffects private constructor(
    private val noise: NoiseSuppressor?,
    private val echo: AcousticEchoCanceler?,
) {
    val noiseOn: Boolean get() = noise != null
    val echoOn: Boolean get() = echo != null

    fun release() {
        runCatching { noise?.release() }
        runCatching { echo?.release() }
    }

    companion object {
        fun attach(sessionId: Int, echoCancel: Boolean): MicEffects {
            val noise = if (NoiseSuppressor.isAvailable()) {
                runCatching { NoiseSuppressor.create(sessionId)?.apply { setEnabled(true) } }.getOrNull()
            } else null
            val echo = if (echoCancel && AcousticEchoCanceler.isAvailable()) {
                runCatching { AcousticEchoCanceler.create(sessionId)?.apply { setEnabled(true) } }.getOrNull()
            } else null
            return MicEffects(noise, echo)
        }
    }
}

/** Distancia de escucha y calibración; solo números, en el teléfono. */
class ListenPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var distance: ListenDistance
        get() = ListenDistance.entries.firstOrNull { it.name == prefs.getString(KEY_DISTANCE, null) } ?: ListenDistance.NEAR
        set(value) = prefs.edit().putString(KEY_DISTANCE, value.name).apply()

    var calibratedDb: Float?
        get() = prefs.getFloat(KEY_CALIBRATED, Float.NaN).takeUnless { it.isNaN() }
        set(value) = prefs.edit().putFloat(KEY_CALIBRATED, value ?: Float.NaN).apply()

    fun gate(): NearFieldGate = NearFieldGate(distance, calibratedDb)

    fun minDb(): Float = distance.minDb(calibratedDb)

    private companion object {
        const val PREFS = "voice"
        const val KEY_DISTANCE = "listen_distance"
        const val KEY_CALIBRATED = "listen_calibrated_db"
    }
}

/** Mide tu voz 3 s («Di una frase normal») y devuelve su nivel; el audio no se guarda. */
object MicCalibration {
    private const val SAMPLE_RATE = 16_000
    private const val FRAME = SAMPLE_RATE / 10
    private const val FRAMES = 30

    /** [onResult] llega en el hilo principal, con null si no se pudo medir. */
    @SuppressLint("MissingPermission")
    fun measure(context: Context, onResult: (Float?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val owner = Any()
        WakeWord.pause(owner)
        Thread({
            val level = runCatching {
                val min = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                )
                val record = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(min, FRAME * 2 * 4),
                )
                val effects = MicEffects.attach(record.audioSessionId, echoCancel = false)
                try {
                    record.startRecording()
                    val buffer = ShortArray(FRAME)
                    val levels = FloatArray(FRAMES) { -90f }
                    for (i in 0 until FRAMES) {
                        val read = record.read(buffer, 0, FRAME)
                        if (read < 0) break
                        levels[i] = BargeInGate.levelDb(buffer, read)
                    }
                    NearFieldGate.calibrate(levels)
                } finally {
                    effects.release()
                    runCatching { record.stop() }
                    record.release()
                }
            }.getOrNull()
            main.post {
                WakeWord.resume(owner)
                onResult(level)
            }
        }, "zafiro-calibrate").start()
    }
}
