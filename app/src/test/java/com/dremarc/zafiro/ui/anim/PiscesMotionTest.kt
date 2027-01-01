package com.dremarc.zafiro.ui.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PiscesMotionTest {

    @Test
    fun pencilDrawsTheFishBeforeTheySwim() {
        val start = loadingPose(0)
        assertEquals(0f, start.firstDrawn, 0f)
        assertEquals(0f, start.secondDrawn, 0f)
        assertEquals(0f, start.turn, 0f)
        val drawn = loadingPose(1500)
        assertEquals(1f, drawn.firstDrawn, 0f)
        assertEquals(1f, drawn.secondDrawn, 0f)
        assertNull(drawn.gap)
    }

    /** Negativo es al revés del reloj, porque en pantalla la y crece hacia abajo. */
    @Test
    fun turnsCounterclockwiseOnceEverySixSeconds() {
        var last = loadingPose(0).turn
        for (ms in 50L..20_000L step 50L) {
            val turn = loadingPose(ms).turn
            assertTrue("a los $ms ms", turn <= last)
            last = turn
        }
        assertEquals(-GuppyGeometry.TAU, loadingPose(12_000).turn - loadingPose(12_000L - TURN_MS).turn, 1e-3f)
    }

    @Test
    fun loadingNeverJumps() {
        var previous = loadingPose(0)
        for (ms in 16L..12_000L step 16L) {
            val pose = loadingPose(ms)
            for (fish in 0..1) assertEquals("giro a los $ms ms", previous.turnOf(fish), pose.turnOf(fish), 0.03f)
            assertEquals("nado a los $ms ms", previous.alive, pose.alive, 0.05f)
            previous = pose
        }
    }

    @Test
    fun lineIsRedrawnEightTimesASecond() {
        assertEquals(6, (0L until 750L step 125L).map { swimmingPose(it).redraw }.distinct().size)
        assertEquals(swimmingPose(0).redraw, swimmingPose(750).redraw)
    }

    @Test
    fun retracedStretchStaysInTheOutline() {
        for (ms in 0L..9000L step 40L) {
            val pose = swimmingPose(ms)
            for (fish in 0..1) assertTrue(pose.gapOf(fish)!! in 0f..1f)
        }
    }
}
