package com.dremarc.zafiro.ui.anim

import kotlin.math.PI
import kotlin.math.abs

const val CYCLE_MS = 4400
const val FRAMES = 264f

/** Desplazamiento por eje de cada pez al separarse, en unidades de la caja de diseño de 256. */
const val SPLIT_DISTANCE = 52f

/** Curva de ida del reparto: el eje x sale rápido, el eje y llega tarde (trayectoria curva). */
val SPLIT_CURVE = CubicCurve(0.15f, 0f, 0.35f, 1f)
val SPLIT_CURVE_LATE = CubicCurve(0.65f, 0f, 0.85f, 1f)

private val SPIN_IN = CubicCurve(0.5f, 0f, 0.3f, 1f)
private val SPIN_OUT = CubicCurve(0.45f, 0f, 0.45f, 1f)

private const val SPIN_END = 4f * PI.toFloat()
private const val SPIN_TOTAL = 6f * PI.toFloat()

/** Giro del par (radianes) y desplazamiento del pez azul; el cian va en espejo. */
data class PiscesPose(
    val rotation: Float,
    val blueX: Float,
    val blueY: Float,
) {
    val cyanX: Float get() = -blueX
    val cyanY: Float get() = -blueY
}

class CubicCurve(private val x1: Float, private val y1: Float, private val x2: Float, private val y2: Float) {
    private fun bezier(t: Float, a: Float, b: Float): Float {
        val u = 1f - t
        return 3f * u * u * t * a + 3f * u * t * t * b + t * t * t
    }

    private fun slope(t: Float, a: Float, b: Float): Float {
        val u = 1f - t
        return 3f * u * u * a + 6f * u * t * (b - a) + 3f * t * t * (1f - b)
    }

    /** Resuelve x(t) = x con Newton y biseccion de respaldo, y devuelve y(t). */
    operator fun invoke(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        var t = x
        for (i in 0 until 8) {
            val err = bezier(t, x1, x2) - x
            if (abs(err) < 1e-6f) return bezier(t, y1, y2)
            val d = slope(t, x1, x2)
            if (abs(d) < 1e-6f) break
            t = (t - err / d).coerceIn(0f, 1f)
        }
        var lo = 0f
        var hi = 1f
        t = x
        for (i in 0 until 30) {
            if (bezier(t, x1, x2) < x) lo = t else hi = t
            t = (lo + hi) / 2f
        }
        return bezier(t, y1, y2)
    }
}

private fun span(frame: Float, from: Float, to: Float) = ((frame - from) / (to - from)).coerceIn(0f, 1f)

/** Pose en el instante `progress` (0..1) del ciclo de 264 fotogramas a 60 fps. */
fun piscesPose(progress: Float): PiscesPose {
    val frame = progress.coerceIn(0f, 1f) * FRAMES
    val rotation = when {
        frame < 112f -> SPIN_END * SPIN_IN(span(frame, 0f, 112f))
        frame < 192f -> SPIN_END
        else -> SPIN_END + (SPIN_TOTAL - SPIN_END) * SPIN_OUT(span(frame, 192f, FRAMES))
    }
    val out = frame < 152f
    val x: Float
    val y: Float
    if (frame <= 112f || frame >= 192f) {
        x = 0f
        y = 0f
    } else if (out) {
        val t = span(frame, 112f, 152f)
        x = SPLIT_DISTANCE * SPLIT_CURVE(t)
        y = -SPLIT_DISTANCE * SPLIT_CURVE_LATE(t)
    } else {
        val t = span(frame, 152f, 192f)
        x = SPLIT_DISTANCE * (1f - SPLIT_CURVE_LATE(t))
        y = -SPLIT_DISTANCE * (1f - SPLIT_CURVE(t))
    }
    return PiscesPose(rotation, x, y)
}
