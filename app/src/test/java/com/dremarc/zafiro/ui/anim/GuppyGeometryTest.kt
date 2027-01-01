package com.dremarc.zafiro.ui.anim

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sqrt

class GuppyGeometryTest {

    private val edges = listOf(GuppyGeometry.outline, GuppyGeometry.dorsalFin, GuppyGeometry.bellyFin)

    private fun fish(pose: PiscesPose, fish: Int, swim: Float): List<FloatArray> = edges.map { shape ->
        FloatArray(shape.size).also { GuppyGeometry.place(shape, pose.turnOf(fish), pose.phaseOf(fish), pose.alive * swim, it) }
    }

    private fun closest(a: List<FloatArray>, b: List<FloatArray>): Float {
        var best = Float.MAX_VALUE
        for (p in a) for (q in b) for (i in p.indices step 2) for (j in q.indices step 2) {
            val dx = p[i] - q[j]
            val dy = p[i + 1] - q[j + 1]
            best = minOf(best, dx * dx + dy * dy)
        }
        return sqrt(best)
    }

    @Test
    fun outlineIsClosedAndEven() {
        val o = GuppyGeometry.outline
        assertEquals(o[0], o[o.size - 2], 1e-4f)
        assertEquals(o[1], o[o.size - 1], 1e-4f)
        assertTrue(o.all { it.isFinite() })
    }

    /** El trazo tiene grosor y tiembla: aun así queda papel entre los dos, del tamaño del chat al de Inicio. */
    @Test
    fun fishNeverTouchWhileSwimming() {
        for (reach in listOf(18f, 28f, 60f, 104f)) {
            val stroke = guppyStroke(reach)
            val radius = reach - stroke / 2
            val swim = if (radius >= DETAIL_RADIUS) GuppyGeometry.SWIM else GuppyGeometry.SWIM_SMALL
            for (ms in 0L..6000L step 75L) {
                val pose = swimmingPose(ms)
                val free = closest(fish(pose, 0, swim), fish(pose, 1, swim)) * radius - stroke
                assertTrue("a $reach dp, $ms ms quedan $free dp", free > 0.4f)
            }
        }
    }

    @Test
    fun fishStayCloseTogether() {
        val gap = closest(fish(StillPisces, 0, 0f), fish(StillPisces, 1, 0f))
        assertTrue("separación $gap", gap in 0.09f..0.16f)
    }

    /** Así nada se corta en el borde ni pisa lo que va debajo. */
    @Test
    fun fishStayInsideTheirCircle() {
        for (ms in 0L..6000L step 50L) {
            val pose = swimmingPose(ms)
            for (shape in fish(pose, 0, GuppyGeometry.SWIM) + fish(pose, 1, GuppyGeometry.SWIM)) {
                for (i in shape.indices step 2) assertTrue("a los $ms ms", hypot(shape[i], shape[i + 1]) <= 1f)
            }
        }
    }

    @Test
    fun secondFishIsTheFirstOneTurnedHalfway() {
        val a = FloatArray(GuppyGeometry.outline.size)
        val b = FloatArray(GuppyGeometry.outline.size)
        GuppyGeometry.place(GuppyGeometry.outline, 0f, 0f, 0f, a)
        GuppyGeometry.place(GuppyGeometry.outline, PI.toFloat(), 0f, 0f, b)
        assertArrayEquals(a, FloatArray(b.size) { -b[it] }, 1e-4f)
    }
}
