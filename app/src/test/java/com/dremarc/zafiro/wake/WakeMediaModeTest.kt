package com.dremarc.zafiro.wake

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeMediaModeTest {
    @Test
    fun mediaRulesOnlyInStrictMode() {
        assertTrue(WakeMediaPolicy.applyMediaRules(WakeMediaMode.STRICT, true))
        assertFalse(WakeMediaPolicy.applyMediaRules(WakeMediaMode.STRICT, false))
        assertFalse(WakeMediaPolicy.applyMediaRules(WakeMediaMode.PAUSE, true))
        assertFalse(WakeMediaPolicy.applyMediaRules(WakeMediaMode.NORMAL, true))
    }

    @Test
    fun pauseModeSleepsWhileMediaPlaysAndResumesAfterDelay() {
        val gate = MediaSleepGate(resumeDelayMs = 1_500L)
        assertFalse(gate.sleeping(WakeMediaMode.PAUSE, false, 0L))
        assertTrue(gate.sleeping(WakeMediaMode.PAUSE, true, 1_000L))
        assertTrue(gate.sleeping(WakeMediaMode.PAUSE, false, 1_500L))
        assertFalse(gate.sleeping(WakeMediaMode.PAUSE, false, 2_500L))
    }

    @Test
    fun briefGapKeepsSleeping() {
        val gate = MediaSleepGate(resumeDelayMs = 1_500L)
        assertTrue(gate.sleeping(WakeMediaMode.PAUSE, true, 0L))
        assertTrue(gate.sleeping(WakeMediaMode.PAUSE, false, 500L))
        assertTrue(gate.sleeping(WakeMediaMode.PAUSE, true, 1_000L))
        assertTrue(gate.sleeping(WakeMediaMode.PAUSE, false, 2_000L))
    }

    @Test
    fun otherModesNeverSleep() {
        val gate = MediaSleepGate()
        assertFalse(gate.sleeping(WakeMediaMode.STRICT, true, 0L))
        assertFalse(gate.sleeping(WakeMediaMode.NORMAL, true, 10L))
    }

    @Test
    fun switchingAwayFromPauseWakesImmediately() {
        val gate = MediaSleepGate()
        assertTrue(gate.sleeping(WakeMediaMode.PAUSE, true, 0L))
        assertFalse(gate.sleeping(WakeMediaMode.NORMAL, true, 10L))
        assertFalse(gate.sleeping(WakeMediaMode.PAUSE, false, 20L))
    }
}
