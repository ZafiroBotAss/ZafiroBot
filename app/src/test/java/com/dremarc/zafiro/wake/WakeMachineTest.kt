package com.dremarc.zafiro.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeMachineTest {
    @Test
    fun backoffDoublesUpToTheCap() {
        val backoff = WakeBackoff()
        val steps = List(7) { backoff.next() }
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L, 30_000L), steps)
        backoff.reset()
        assertEquals(2_000L, backoff.next())
    }

    @Test
    fun gateOpensAndClosesCapturing() {
        val machine = WakeMachine()
        machine.gateOpened()
        assertEquals(WakeMode.CAPTURING, machine.mode)
        machine.gateClosed()
        assertEquals(WakeMode.IDLE_LISTENING, machine.mode)
    }

    @Test
    fun releaseForPanelThenReacquire() {
        val machine = WakeMachine()
        machine.gateOpened()
        machine.released()
        assertEquals(WakeMode.RELEASED_FOR_PANEL, machine.mode)
        machine.gateOpened()
        assertEquals(WakeMode.RELEASED_FOR_PANEL, machine.mode)
        machine.reacquired()
        assertEquals(WakeMode.IDLE_LISTENING, machine.mode)
    }

    @Test
    fun micFailuresBackOffAndNoticeOnlyOnce() {
        val machine = WakeMachine()
        assertEquals(2_000L, machine.micFailed())
        assertFalse(machine.shouldNotify())
        assertEquals(4_000L, machine.micFailed())
        assertEquals(8_000L, machine.micFailed())
        assertEquals(WakeMode.ERROR_BACKOFF, machine.mode)
        assertTrue(machine.shouldNotify())
        machine.micFailed()
        assertFalse(machine.shouldNotify())
    }

    @Test
    fun stableFramesResetBackoff() {
        val machine = WakeMachine()
        machine.micFailed()
        machine.micFailed()
        repeat(WakeMachine.STABLE_FRAMES) { machine.frameRead() }
        assertEquals(WakeMode.IDLE_LISTENING, machine.mode)
        assertEquals(0, machine.backoff.failures)
        assertEquals(2_000L, machine.micFailed())
    }

    @Test
    fun otherMicSuspendsWithoutRestartAndNotifiesOnce() {
        val machine = WakeMachine()
        machine.suspended(true)
        assertEquals(WakeMode.SUSPENDED_BY_OTHER_MIC, machine.mode)
        assertTrue(machine.shouldNotify())
        machine.suspended(true)
        assertFalse(machine.shouldNotify())
        machine.suspended(false)
        assertEquals(WakeMode.IDLE_LISTENING, machine.mode)
    }

    @Test
    fun suspensionDoesNotOverrideRelease() {
        val machine = WakeMachine()
        machine.released()
        machine.suspended(true)
        assertEquals(WakeMode.RELEASED_FOR_PANEL, machine.mode)
    }

    @Test
    fun changesAreReported() {
        val seen = mutableListOf<Pair<WakeMode, WakeMode>>()
        val machine = WakeMachine(onChange = { a, b -> seen += a to b })
        machine.gateOpened()
        machine.gateOpened()
        machine.released()
        assertEquals(
            listOf(
                WakeMode.IDLE_LISTENING to WakeMode.CAPTURING,
                WakeMode.CAPTURING to WakeMode.RELEASED_FOR_PANEL,
            ),
            seen,
        )
    }

    @Test
    fun mutedDetectorWaitsLongerWhileMediaPlays() {
        val detector = MutedMicDetector()
        val zeros = ShortArray(WakeSpec.SAMPLE_RATE)
        val needed = WakeSpec.SAMPLE_RATE * MutedPolicy.seconds(true)
        var muted = false
        repeat(MutedPolicy.seconds(false)) { muted = detector.feed(zeros, zeros.size, needed) }
        assertFalse(muted)
        repeat(MutedPolicy.seconds(true) - MutedPolicy.seconds(false)) { muted = detector.feed(zeros, zeros.size, needed) }
        assertTrue(muted)
    }

    @Test
    fun mutedDetectorKeepsDefaultWithoutMedia() {
        val detector = MutedMicDetector()
        val zeros = ShortArray(WakeSpec.SAMPLE_RATE)
        var muted = false
        repeat(WakeSpec.MUTED_SECONDS) { muted = detector.feed(zeros) }
        assertTrue(muted)
    }
}
