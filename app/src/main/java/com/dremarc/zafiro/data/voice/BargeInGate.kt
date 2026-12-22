package com.dremarc.zafiro.data.voice

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Decide si "alguien habla" mientras Zafiro habla, solo con el volumen de cada trozo de audio.
 * Es un detector de voz sencillo: el día que se cambie por uno de IA (Silero VAD), solo cambia esta clase.
 *
 * Cómo funciona:
 * - Aprende el "ruido de fondo" (lo que queda de la voz de Zafiro tras la cancelación de eco).
 * - Si el volumen supera ese fondo por [marginDb] durante [requiredMs] seguidos, avisa una vez.
 * - Durante los primeros [warmUpMs] solo aprende, para no confundir el arranque de la propia voz.
 *
 * Pistas para ajustar en el teléfono: si se corta solo, sube [marginDb] o [requiredMs];
 * si no te oye, bájalos. No es seguro para hilos: úsala desde un solo hilo.
 */
class BargeInGate(
    private val marginDb: Float = DEFAULT_MARGIN_DB,
    private val requiredMs: Int = DEFAULT_REQUIRED_MS,
    private val warmUpMs: Int = DEFAULT_WARM_UP_MS,
    private val minLevelDb: Float = DEFAULT_MIN_LEVEL_DB,
    /** Pausas cortas (entre sílabas) que no reinician la cuenta. */
    private val gapToleranceMs: Int = DEFAULT_GAP_MS,
) {
    private var elapsedMs = 0
    private var floorDb = Float.NaN
    private var voicedMs = 0
    private var gapMs = 0
    private var fired = false

    /** Nivel de fondo aprendido, en dB respecto al máximo (negativo). Para depurar. */
    val noiseFloorDb: Float get() = floorDb

    fun reset() {
        elapsedMs = 0
        floorDb = Float.NaN
        voicedMs = 0
        gapMs = 0
        fired = false
    }

    /**
     * Pasa un trozo de audio con su nivel [levelDb] y su duración [frameMs].
     * Devuelve true solo la primera vez que detecta voz sostenida.
     */
    fun offer(levelDb: Float, frameMs: Int): Boolean {
        if (fired) return false
        elapsedMs += frameMs
        if (floorDb.isNaN()) floorDb = levelDb
        val threshold = max(minLevelDb, floorDb + marginDb)
        val loud = levelDb >= threshold
        if (elapsedMs <= warmUpMs) {
            // Al principio solo se aprende: el fondo sube rápido hasta lo que suena.
            floorDb = if (levelDb > floorDb) floorDb + (levelDb - floorDb) * WARM_UP_RISE else floorDb + (levelDb - floorDb) * FALL
            return false
        }
        if (loud) {
            voicedMs += frameMs
            gapMs = 0
            // Sube muy despacio: tu voz de 300 ms casi no lo mueve, pero un eco que no se va termina aprendido.
            floorDb += (levelDb - floorDb) * SLOW_RISE
        } else {
            gapMs += frameMs
            if (gapMs > gapToleranceMs) voicedMs = 0
            floorDb += (levelDb - floorDb) * (if (levelDb < floorDb) FALL else RISE)
        }
        if (voicedMs >= requiredMs) {
            fired = true
            return true
        }
        return false
    }

    companion object {
        const val DEFAULT_MARGIN_DB = AudioTuning.BargeIn.MARGIN_DB
        const val DEFAULT_REQUIRED_MS = AudioTuning.BargeIn.REQUIRED_MS
        const val DEFAULT_WARM_UP_MS = AudioTuning.BargeIn.WARM_UP_MS
        const val DEFAULT_MIN_LEVEL_DB = AudioTuning.BargeIn.MIN_LEVEL_DB
        const val DEFAULT_GAP_MS = AudioTuning.BargeIn.GAP_MS
        private const val WARM_UP_RISE = 0.5f
        private const val RISE = 0.05f
        private const val SLOW_RISE = 0.01f
        private const val FALL = 0.2f
        private const val SILENCE_DB = -90f

        /** Nivel en dB (0 = volumen máximo) de muestras PCM de 16 bits. */
        fun levelDb(samples: ShortArray, count: Int = samples.size): Float {
            if (count <= 0) return SILENCE_DB
            var sum = 0.0
            for (i in 0 until count) {
                val s = samples[i] / 32768.0
                sum += s * s
            }
            val rms = sqrt(sum / count)
            return if (rms <= 0.0) SILENCE_DB else max(SILENCE_DB, (20 * log10(rms)).toFloat())
        }
    }
}
