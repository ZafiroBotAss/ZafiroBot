package com.dremarc.zafiro.ui.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class PiscesMotionTest {

    private fun at(frame: Float) = piscesPose(frame / 264f)

    @Test
    fun loopsSeamlessly() {
        val start = piscesPose(0f)
        val end = piscesPose(1f)
        assertEquals(cos(start.rotation), cos(end.rotation), 1e-4f)
        assertEquals(sin(start.rotation), sin(end.rotation), 1e-4f)
        assertEquals(start.blueX, end.blueX, 1e-4f)
        assertEquals(start.blueY, end.blueY, 1e-4f)
        assertEquals(0f, start.rotation, 1e-4f)
    }

    @Test
    fun rotationIsMonotonicWithTwoTurnsThenOneMore() {
        var last = -1f
        for (i in 0..264) {
            val r = at(i.toFloat()).rotation
            assertTrue("frame $i", r >= last - 1e-4f)
            last = r
        }
        assertEquals(4 * PI.toFloat(), at(112f).rotation, 1e-3f)
        assertEquals(4 * PI.toFloat(), at(192f).rotation, 1e-3f)
        assertEquals(6 * PI.toFloat(), at(264f).rotation, 1e-3f)
    }

    @Test
    fun noSplitOutsideTheMiddlePhases() {
        for (f in listOf(0f, 50f, 112f, 192f, 230f, 264f)) {
            val p = at(f)
            assertEquals("frame $f", 0f, hypot(p.blueX, p.blueY), 1e-4f)
        }
    }

    @Test
    fun maximumSplitIsDiagonalAtFrame152() {
        val p = at(152f)
        assertEquals(SPLIT_DISTANCE, p.blueX, 1e-3f)
        assertEquals(-SPLIT_DISTANCE, p.blueY, 1e-3f)
        assertEquals(SPLIT_DISTANCE * Math.sqrt(2.0).toFloat(), hypot(p.blueX, p.blueY), 1e-2f)
        assertEquals(-p.blueX, p.cyanX, 1e-6f)
        assertEquals(-p.blueY, p.cyanY, 1e-6f)
    }

    @Test
    fun splitGrowsThenShrinksContinuously() {
        var last = 0f
        for (f in 112..152) {
            val d = hypot(at(f.toFloat()).blueX, at(f.toFloat()).blueY)
            assertTrue("out $f", d >= last - 1e-4f)
            last = d
        }
        for (f in 152..192) {
            val d = hypot(at(f.toFloat()).blueX, at(f.toFloat()).blueY)
            assertTrue("back $f", d <= last + 1e-4f)
            last = d
        }
        var prev = at(0f)
        for (i in 1..2640) {
            val p = piscesPose(i / 2640f)
            assertTrue(hypot(p.blueX - prev.blueX, p.blueY - prev.blueY) < 2f)
            assertTrue(p.rotation - prev.rotation < 0.2f)
            prev = p
        }
    }

    @Test
    fun cubicCurveHitsEndpointsAndIsMonotonic() {
        val curve = CubicCurve(0.5f, 0f, 0.3f, 1f)
        assertEquals(0f, curve(0f), 1e-6f)
        assertEquals(1f, curve(1f), 1e-6f)
        var last = 0f
        for (i in 1..100) {
            val y = curve(i / 100f)
            assertTrue(y >= last - 1e-5f)
            last = y
        }
    }
}
