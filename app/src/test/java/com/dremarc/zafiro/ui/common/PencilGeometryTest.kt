package com.dremarc.zafiro.ui.common

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PencilGeometryTest {

    private fun FloatArray.xs() = filterIndexed { i, _ -> i % 2 == 0 }
    private fun FloatArray.ys() = filterIndexed { i, _ -> i % 2 == 1 }

    @Test
    fun sameSeedDrawsTheSameLine() {
        val line = floatArrayOf(0f, 10f, 300f, 10f)
        assertArrayEquals(PencilGeometry.wobble(line, 4, 1f, 1f), PencilGeometry.wobble(line, 4, 1f, 1f), 0f)
        assertFalse(PencilGeometry.wobble(line, 4, 1f, 1f).contentEquals(PencilGeometry.wobble(line, 5, 1f, 1f)))
    }

    @Test
    fun lineNeverDriftsFarFromTheRuler() {
        for (seed in 0..40) {
            val points = PencilGeometry.wobble(floatArrayOf(0f, 10f, 800f, 10f), seed, 1f, 1f)
            assertTrue(points.ys().all { abs(it - 10f) <= 1.31f })
            assertTrue(points.xs().last() in 798f..802f)
        }
    }

    @Test
    fun boxStaysInsideItsElement() {
        for (seed in 0..40) {
            val corners = PencilGeometry.boxCorners(200f, 60f, seed, 1f)
            assertTrue(corners.xs().all { it in 0f..200f })
            // La punta que se pasa arriba puede salirse un poco, como en el papel.
            assertTrue(corners.ys().all { it in -2f..60f })
        }
    }

    @Test
    fun tornEdgeCrossesTheWholeSheet() {
        for (seed in 0..40) {
            val edge = PencilGeometry.tornEdge(360f, 7f, seed, 1f)
            assertEquals(0f, edge.first(), 0f)
            assertEquals(360f, edge[edge.size - 2], 0f)
            assertEquals(edge.xs(), edge.xs().sorted())
            assertTrue(edge.ys().all { it in 0f..7f })
        }
    }

    @Test
    fun emptyOrTinyElementsDoNotCrash() {
        PencilGeometry.wobble(PencilGeometry.boxCorners(0f, 0f, 1, 3f), 1, 1f, 3f)
        PencilGeometry.wobble(PencilGeometry.circle(0f, 0f, 0f, 1), 1, 1f, 3f)
        assertEquals(2, PencilGeometry.tornEdge(0f, 7f, 1, 3f).size)
    }
}
