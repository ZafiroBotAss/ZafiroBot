package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BargeInGateTest {

    private fun BargeInGate.feed(levelDb: Float, ms: Int, frameMs: Int = 20): Boolean {
        var fired = false
        repeat(ms / frameMs) { if (offer(levelDb, frameMs)) fired = true }
        return fired
    }

    @Test
    fun quietEchoNeverFires() {
        val gate = BargeInGate()
        assertFalse(gate.feed(-55f, 3_000))
    }

    @Test
    fun sustainedVoiceAboveEchoFires() {
        val gate = BargeInGate()
        assertFalse(gate.feed(-55f, 600))
        assertTrue(gate.feed(-25f, 400))
    }

    @Test
    fun shortBlipDoesNotFire() {
        val gate = BargeInGate()
        gate.feed(-55f, 600)
        assertFalse(gate.feed(-25f, 200))
        assertFalse(gate.feed(-55f, 400))
    }

    @Test
    fun shortGapsBetweenSyllablesKeepCounting() {
        val gate = BargeInGate()
        gate.feed(-55f, 600)
        assertFalse(gate.feed(-25f, 160))
        assertFalse(gate.feed(-55f, 40))
        assertTrue(gate.feed(-25f, 160))
    }

    @Test
    fun loudStartDuringWarmUpIsLearnedNotTriggered() {
        // Zafiro arranca a hablar fuerte: durante el arranque solo aprende y no se corta solo.
        val gate = BargeInGate()
        assertFalse(gate.feed(-30f, 2_000))
    }

    @Test
    fun firesOnlyOnceUntilReset() {
        val gate = BargeInGate()
        gate.feed(-55f, 600)
        assertTrue(gate.feed(-25f, 400))
        assertFalse(gate.feed(-25f, 400))
        gate.reset()
        gate.feed(-55f, 600)
        assertTrue(gate.feed(-25f, 400))
    }

    @Test
    fun belowAbsoluteMinimumIgnored() {
        val gate = BargeInGate()
        gate.feed(-85f, 600)
        assertFalse(gate.feed(-50f, 1_000))
    }

    @Test
    fun levelOfSilenceAndFullScale() {
        assertEquals(-90f, BargeInGate.levelDb(ShortArray(320)), 0.01f)
        val loud = ShortArray(320) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        assertEquals(0f, BargeInGate.levelDb(loud), 0.1f)
        assertEquals(-90f, BargeInGate.levelDb(ShortArray(0)), 0.01f)
    }
}
