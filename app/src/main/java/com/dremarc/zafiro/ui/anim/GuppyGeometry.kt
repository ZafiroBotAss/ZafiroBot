package com.dremarc.zafiro.ui.anim

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Forma de los dos guppys, sin Compose para poder probarla. Las listas van planas: x0, y0, x1, y1…
 *
 * Cada pez está dibujado recto (x: 0 en la nariz; y: positivo hacia el lomo) y se dobla sobre un círculo,
 * así los dos juntos forman un yin y yang. Al final todo cabe en un círculo de radio 1, también nadando.
 * Boceto y medidas: ronda 4 de los guppys a lápiz (yy.py).
 */
internal object GuppyGeometry {
    const val TAU = 2f * PI.toFloat()

    /** Cuánto se mueve la cola al nadar. En chico va menos, para que los dos no se toquen. */
    const val SWIM = 0.17f
    const val SWIM_SMALL = 0.12f

    /** Desfase del nado del segundo pez: no aletean a la vez. */
    const val SECOND_PHASE = 1.7f

    private const val NOSE_DEGREES = 150f
    private const val RADIUS = 0.46f
    private const val SPAN_DEGREES = 164f * 0.545f / RADIUS
    private const val OUTLINE_POINTS = 150

    private val back = spline(
        0f, .045f, .012f, .092f, .050f, .142f, .115f, .180f, .20f, .192f, .30f, .168f, .40f, .118f, .49f, .082f,
    )
    private val belly = spline(
        .49f, -.070f, .42f, -.092f, .33f, -.134f, .235f, -.166f, .145f, -.158f, .07f, -.112f, .024f, -.055f, .002f, 0f, 0f, .045f,
    )

    /** Cola corta y abierta, con el borde ondulado de un abanico. */
    private val tail = spline(
        .49f, .082f, .54f, .150f, .61f, .270f, .685f, .358f, .735f, .378f, .765f, .345f, .787f, .275f, .822f, .215f,
        .826f, .135f, .850f, .060f, .842f, -.020f, .846f, -.105f, .812f, -.170f, .795f, -.245f, .755f, -.300f,
        .715f, -.305f, .655f, -.255f, .59f, -.180f, .535f, -.108f, .49f, -.070f,
    )

    /** Contorno cerrado, con puntos a la misma distancia: empieza y termina en la nariz. */
    val outline: FloatArray = evenly(back + tail.drop(2) + belly.drop(2), OUTLINE_POINTS)
    val dorsalFin: FloatArray = spline(.215f, .190f, .255f, .255f, .32f, .305f, .395f, .312f, .415f, .285f, .395f, .210f, .365f, .135f)
    val bellyFin: FloatArray = spline(.255f, -.160f, .300f, -.205f, .345f, -.218f, .348f, -.180f, .335f, -.132f)
    val mouth: FloatArray = spline(.001f, .020f, .022f, .012f, .042f, -.006f)
    val tailBase: FloatArray = spline(.49f, .082f, .515f, .045f, .522f, .005f, .513f, -.035f, .49f, -.070f)
    val rays: List<FloatArray> = listOf(
        spline(.570f, .110f, .635f, .200f, .705f, .290f),
        spline(.585f, .006f, .670f, .014f, .765f, .016f),
        spline(.570f, -.090f, .630f, -.155f, .700f, -.225f),
    )
    val eye: FloatArray = floatArrayOf(.082f, .052f)

    val longest: Int = maxOf(outline.size, dorsalFin.size, bellyFin.size)

    /**
     * Pone [shape] en su sitio: la cola ondula según [phase], el cuerpo se dobla sobre el círculo y todo gira [turn]
     * radianes (negativo: al revés del reloj). Escribe en [out] y devuelve cuántos números escribió.
     */
    fun place(shape: FloatArray, turn: Float, phase: Float, swim: Float, out: FloatArray): Int {
        for (i in shape.indices step 2) {
            val x = shape[i]
            var y = shape[i + 1]
            if (swim > 0f) {
                val along = 1.5f * x - 0.3f
                val reach = 0.10f + 0.05f * (-along).coerceAtLeast(0f) + 0.62f * along.coerceAtLeast(0f).pow(1.5f)
                y += swim * reach * sin(phase - 3.3f * along)
            }
            val angle = (NOSE_DEGREES + SPAN_DEGREES * x) / 360f * TAU + turn
            val radius = RADIUS + 0.055f * ease((x - 0.05f) / 0.6f) + y
            out[i] = radius * cos(angle)
            out[i + 1] = radius * sin(angle)
        }
        return shape.size
    }

    fun ease(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** Curva suave (Catmull-Rom) que pasa por todos los puntos. */
    private fun spline(vararg p: Float): FloatArray {
        val count = p.size / 2
        fun at(i: Int, axis: Int) = p[i.coerceIn(0, count - 1) * 2 + axis]
        val out = FloatArray(((count - 1) * STEPS + 1) * 2)
        out[0] = p[0]
        out[1] = p[1]
        var n = 2
        for (i in 0 until count - 1) {
            for (k in 1..STEPS) {
                val t = k / STEPS.toFloat()
                for (axis in 0..1) {
                    val a = at(i - 1, axis)
                    val b = at(i, axis)
                    val c = at(i + 1, axis)
                    val d = at(i + 2, axis)
                    out[n++] = 0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t)
                }
            }
        }
        return out
    }

    private fun evenly(points: FloatArray, parts: Int): FloatArray {
        val last = points.size / 2 - 1
        val along = FloatArray(last + 1)
        for (i in 1..last) {
            // A lo largo del cuerpo una unidad mide más que a lo ancho, porque va sobre el círculo.
            val dx = (points[i * 2] - points[i * 2 - 2]) * SPAN_DEGREES / 360f * TAU * RADIUS
            along[i] = along[i - 1] + hypot(dx, points[i * 2 + 1] - points[i * 2 - 1])
        }
        val out = FloatArray((parts + 1) * 2)
        var i = 1
        for (k in 0..parts) {
            val want = along[last] * k / parts
            while (i < last && along[i] < want) i++
            val step = along[i] - along[i - 1]
            val t = if (step > 0f) ((want - along[i - 1]) / step).coerceIn(0f, 1f) else 0f
            out[k * 2] = points[i * 2 - 2] + (points[i * 2] - points[i * 2 - 2]) * t
            out[k * 2 + 1] = points[i * 2 - 1] + (points[i * 2 + 1] - points[i * 2 - 1]) * t
        }
        return out
    }

    private const val STEPS = 10
}
