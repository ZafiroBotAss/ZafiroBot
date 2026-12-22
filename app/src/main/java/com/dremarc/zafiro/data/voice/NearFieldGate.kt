package com.dremarc.zafiro.data.voice

/**
 * Hasta dónde escuchan los micrófonos propios. Una voz a 2 m llega unos 15 dB más baja que a 30 cm:
 * con Cerca solo pasa la voz de quien tiene el teléfono delante.
 */
enum class ListenDistance(val minDb: Float, val marginDb: Float, val belowCalibrationDb: Float) {
    NEAR(AudioTuning.Gate.NEAR_MIN_DB, AudioTuning.Gate.NEAR_MARGIN_DB, AudioTuning.Gate.NEAR_BELOW_CALIBRATION_DB),
    NORMAL(AudioTuning.Gate.NORMAL_MIN_DB, AudioTuning.Gate.NORMAL_MARGIN_DB, AudioTuning.Gate.NORMAL_BELOW_CALIBRATION_DB),
    FAR(AudioTuning.Gate.FAR_MIN_DB, AudioTuning.Gate.FAR_MARGIN_DB, 0f);

    /** Nivel mínimo; con calibración se fija respecto a tu voz medida (Lejos no la usa). */
    fun minDb(calibratedDb: Float?): Float =
        if (calibratedDb == null || this == FAR) minDb else (calibratedDb - belowCalibrationDb).coerceIn(AudioTuning.Gate.CALIBRATED_MIN_DB, AudioTuning.Gate.CALIBRATED_MAX_DB)
}

/**
 * Puerta de voz cercana, sin Android para probarla. Aprende el ruido de fondo y solo abre si un
 * trozo supera ese fondo por [marginDb] y además el mínimo de cerca [minDb].
 * Para empezar pide [startMs] de voz (ignora golpes y charla lejana); para terminar, [hangoverMs]
 * de calma, así una pausa normal no te corta. No es segura para hilos.
 */
class NearFieldGate(
    private val minDb: Float,
    private val marginDb: Float,
    private val startMs: Int = START_MS,
    private val hangoverMs: Int = HANGOVER_MS,
    private val gapMs: Int = GAP_MS,
) {
    enum class Event { NONE, START, END }

    var floorDb: Float = Float.NaN
        private set
    var speaking: Boolean = false
        private set
    private var loudMs = 0
    private var quietMs = 0
    private var extraMarginDb = 0f
    private var extraStartMs = 0
    private var steadyRise = false

    constructor(distance: ListenDistance, calibratedDb: Float? = null) :
        this(distance.minDb(calibratedDb), distance.marginDb)

    fun adjust(extraMarginDb: Float, extraStartMs: Int, steadyRise: Boolean) {
        this.extraMarginDb = extraMarginDb
        this.extraStartMs = extraStartMs
        this.steadyRise = steadyRise
    }

    fun offer(levelDb: Float, frameMs: Int): Event {
        if (floorDb.isNaN()) floorDb = levelDb.coerceIn(FLOOR_MIN, FLOOR_MAX)
        val loud = levelDb >= minDb && levelDb >= floorDb + marginDb + extraMarginDb
        learn(levelDb, loud, frameMs)
        if (speaking) {
            quietMs = if (loud) 0 else quietMs + frameMs
            if (quietMs < hangoverMs) return Event.NONE
            speaking = false
            loudMs = 0
            quietMs = 0
            return Event.END
        }
        if (loud) {
            loudMs += frameMs
            quietMs = 0
        } else {
            quietMs += frameMs
            if (quietMs > gapMs) loudMs = 0
        }
        if (loudMs < startMs + extraStartMs) return Event.NONE
        speaking = true
        quietMs = 0
        return Event.START
    }

    /** Vuelve a esperar voz; el fondo aprendido se conserva. */
    fun reset() {
        speaking = false
        loudMs = 0
        quietMs = 0
    }

    // Baja rápido, sube despacio y, con voz, muy despacio: un ruido fijo termina siendo fondo.
    private fun learn(levelDb: Float, loud: Boolean, frameMs: Int) {
        val tau = when {
            levelDb < floorDb -> FALL_TAU_MS
            loud -> if (steadyRise) STEADY_RISE_TAU_MS else LOUD_RISE_TAU_MS
            else -> RISE_TAU_MS
        }
        val step = frameMs / (tau + frameMs)
        floorDb = (floorDb + (levelDb - floorDb) * step).coerceIn(FLOOR_MIN, FLOOR_MAX)
    }

    companion object {
        const val START_MS = AudioTuning.Gate.START_MS
        const val HANGOVER_MS = AudioTuning.Gate.HANGOVER_MS
        const val GAP_MS = AudioTuning.Gate.GAP_MS
        private const val FALL_TAU_MS = AudioTuning.Gate.FALL_TAU_MS
        private const val RISE_TAU_MS = AudioTuning.Gate.RISE_TAU_MS
        private const val LOUD_RISE_TAU_MS = AudioTuning.Gate.LOUD_RISE_TAU_MS
        private const val STEADY_RISE_TAU_MS = AudioTuning.Gate.STEADY_RISE_TAU_MS
        private const val FLOOR_MIN = AudioTuning.Gate.FLOOR_MIN_DB
        private const val FLOOR_MAX = AudioTuning.Gate.FLOOR_MAX_DB

        /**
         * Nivel de tu voz a partir de los niveles medidos al decir una frase: el percentil 75 de los
         * trozos que superan en 10 dB al más bajo. Null si casi no hubo voz.
         */
        fun calibrate(levels: FloatArray): Float? {
            if (levels.isEmpty()) return null
            val quiet = levels.min()
            val voiced = levels.filter { it >= quiet + 10f }.sorted()
            if (voiced.size < levels.size / 5 || voiced.isEmpty()) return null
            return voiced[(voiced.size * 3 / 4).coerceAtMost(voiced.lastIndex)]
        }
    }
}
