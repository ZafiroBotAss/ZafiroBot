package com.dremarc.zafiro.data.voice

object AudioTuning {
    object Gate {
        const val START_MS = 280
        const val HANGOVER_MS = 800
        const val GAP_MS = 120
        const val FALL_TAU_MS = 200f
        const val RISE_TAU_MS = 2_000f
        const val LOUD_RISE_TAU_MS = 8_000f
        const val STEADY_RISE_TAU_MS = 1_500f
        const val FLOOR_MIN_DB = -90f
        const val FLOOR_MAX_DB = -20f
        const val NEAR_MIN_DB = -38f
        const val NEAR_MARGIN_DB = 15f
        const val NEAR_BELOW_CALIBRATION_DB = 9f
        const val NORMAL_MIN_DB = -46f
        const val NORMAL_MARGIN_DB = 12f
        const val NORMAL_BELOW_CALIBRATION_DB = 15f
        const val FAR_MIN_DB = -54f
        const val FAR_MARGIN_DB = 10f
        const val CALIBRATED_MIN_DB = -60f
        const val CALIBRATED_MAX_DB = -15f
    }

    object BargeIn {
        const val MARGIN_DB = 12f
        const val REQUIRED_MS = 300
        const val WARM_UP_MS = 400
        const val MIN_LEVEL_DB = -42f
        const val GAP_MS = 60
    }

    object Wake {
        const val MEDIA_EXTRA_MARGIN_DB = 8f
        const val MEDIA_EXTRA_START_MS = 220
        const val PENALTY_STEP_DB = 4f
        const val PENALTY_MS = 60_000L
        const val COOLDOWN_MS = 10_000L
        const val SILENCE_CLOSE_MS = 5_000L
        const val PREROLL_FRAMES = 6

        /** Seguridad mínima de Vosk para aceptar «zafiro» (0 a 1). Más alto = más estricto. */
        const val MIN_CONFIDENCE = 0.75f
    }

    object Listen {
        const val PREROLL_FRAMES = 4
        const val NO_SPEECH_TIMEOUT_S = 10
        const val MAX_SPEECH_S = 30
    }

    object Speech {
        const val MAX_CHUNK = 220
        const val PAUSE_MS = 120L
        const val LEAD_MAX = 80
        const val LEAD_MIN = 30
        const val MIN_PIECE = 30
        const val DEFAULT_RATE = 1.0f
        const val DEFAULT_PITCH = 1.1f
        const val FAST_CLOUD_MS = 1_500L
        const val PROSE_HOLD_CHARS = 200
        const val PROSE_LOOKAHEAD_CHARS = 40
    }

    object Eleven {
        const val STABILITY = 0.4
        const val SIMILARITY_BOOST = 0.75
        const val STYLE = 0.3
        const val SPEAKER_BOOST = true
    }
}
