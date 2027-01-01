package com.dremarc.zafiro.ui.common

import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Geometría del trazo a lápiz, sin Compose para poder probarla. Las listas van planas: x0, y0, x1, y1…
 * La misma semilla da siempre el mismo dibujo, así una caja no tiembla al recomponer.
 */
internal object PencilGeometry {

    /** Recorre [corners] en pasos de [step] y desvía cada punto con una ondulación suave de hasta ~1,3 × [amplitude]. */
    fun wobble(corners: FloatArray, seed: Int, amplitude: Float, unit: Float, step: Float = 5f * unit): FloatArray {
        require(corners.size >= 4 && corners.size % 2 == 0) { "Un trazo necesita dos puntos o más" }
        val random = Random(seed)
        fun wave() = FloatArray(4) { i ->
            when (i) {
                0 -> (55f + random.nextFloat() * 95f) * unit
                1 -> random.nextFloat() * TAU
                2 -> (55f + random.nextFloat() * 95f) * unit
                else -> random.nextFloat() * TAU
            }
        }
        val waveX = wave()
        val waveY = wave()
        fun sway(wave: FloatArray, along: Float) =
            amplitude * (0.75f * sin(along / wave[0] * TAU + wave[1]) + 0.55f * sin(along / wave[2] * TAU + wave[3]))

        val out = ArrayList<Float>()
        var along = 0f
        fun put(x: Float, y: Float) {
            out.add(x + sway(waveX, along))
            out.add(y + sway(waveY, along))
        }
        put(corners[0], corners[1])
        for (i in 2 until corners.size step 2) {
            val ax = corners[i - 2]
            val ay = corners[i - 1]
            val bx = corners[i]
            val by = corners[i + 1]
            val length = hypot(bx - ax, by - ay)
            val parts = (length / step).toInt().coerceAtLeast(1)
            for (k in 1..parts) {
                along += length / parts
                put(ax + (bx - ax) * k / parts, ay + (by - ay) * k / parts)
            }
        }
        return out.toFloatArray()
    }

    /** Esquinas de una caja hecha a mano: algo torcidas y con la línea pasándose en la de arriba a la izquierda. */
    fun boxCorners(width: Float, height: Float, seed: Int, unit: Float): FloatArray {
        val random = Random(seed)
        val inset = 2f * unit
        fun jitter() = (random.nextFloat() - 0.5f) * 2.4f * unit
        val left = inset + jitter() / 2
        val top = inset + jitter() / 2
        return floatArrayOf(
            left, top,
            width - inset + jitter() / 2, inset + jitter() / 2,
            width - inset + jitter() / 2, height - inset + jitter() / 2,
            inset + jitter() / 2, height - inset + jitter() / 2,
            left + 0.8f * unit, top,
            left + minOf(12f * unit, width / 4), top - 2.6f * unit,
        )
    }

    /** Círculo que no cierra perfecto: el final se monta un poco sobre el principio. */
    fun circle(centerX: Float, centerY: Float, radius: Float, seed: Int): FloatArray {
        val phase = Random(seed).nextFloat() * TAU
        val points = 72
        return FloatArray((points + 5) * 2) { i ->
            val k = i / 2
            val angle = START + k * TAU / points
            val r = radius * (1f + 0.012f * sin(2 * angle + phase) - 0.022f * (k - points).coerceAtLeast(0) / 4f)
            if (i % 2 == 0) centerX + r * sin(angle + TAU / 4) else centerY + r * sin(angle)
        }
    }

    /** Borde de una hoja arrancada: de izquierda a derecha, con dientes de hasta [depth]. */
    fun tornEdge(width: Float, depth: Float, seed: Int, unit: Float): FloatArray {
        val random = Random(seed)
        val out = ArrayList<Float>()
        var x = 0f
        while (x < width) {
            out.add(x)
            out.add(depth * (0.5f + 0.25f * sin(x / (32f * unit)) + 0.5f * (random.nextFloat() - 0.5f)))
            x += (3f + random.nextFloat() * 6f) * unit
        }
        out.add(width)
        out.add(depth / 2)
        return out.toFloatArray()
    }

    const val TAU = 6.2831855f
    private const val START = -0.7f
}
