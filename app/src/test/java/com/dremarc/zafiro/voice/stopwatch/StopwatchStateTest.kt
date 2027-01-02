package com.dremarc.zafiro.voice.stopwatch

import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchStateTest {
    private val idle = StopwatchState()

    @Test
    fun `idle counts nothing`() = assertEquals(0L, idle.elapsedMs(99_999))

    @Test
    fun `start then elapsed`() {
        val s = idle.start(1_000)
        assertEquals(StopwatchStatus.RUNNING, s.status)
        assertEquals(5_000L, s.elapsedMs(6_000))
    }

    @Test
    fun `start while running does not restart`() {
        val s = idle.start(1_000)
        assertEquals(s, s.start(9_000))
    }

    @Test
    fun `pause freezes and resume continues across pauses`() {
        val p = idle.start(0).pause(4_000)
        assertEquals(StopwatchStatus.PAUSED, p.status)
        assertEquals(4_000L, p.elapsedMs(50_000))
        val r = p.resume(60_000)
        assertEquals(7_000L, r.elapsedMs(63_000))
        val p2 = r.pause(66_000)
        assertEquals(10_000L, p2.elapsedMs(1_000_000))
    }

    @Test
    fun `invalid transitions are no-ops`() {
        assertEquals(idle, idle.pause(5))
        assertEquals(idle, idle.resume(5))
        val run = idle.start(0)
        assertEquals(run, run.resume(5))
        val paused = run.pause(10)
        assertEquals(paused, paused.pause(20))
    }

    @Test
    fun `stop reports final time and returns to idle`() {
        val (ms, s) = idle.start(1_000).pause(3_000).resume(10_000).stop(12_000)
        assertEquals(4_000L, ms)
        assertEquals(idle, s)
        assertEquals(0L, idle.stop(5).first)
    }

    @Test
    fun `reset clears everything`() {
        assertEquals(idle, idle.start(0).pause(5_000).reset())
    }

    @Test
    fun `restore running keeps counting after process death or reboot`() {
        val s = StopwatchState.restore("RUNNING", 2_000, 10_000, 70_000)
        assertEquals(62_000L, s.elapsedMs(70_000))
    }

    @Test
    fun `restore paused keeps accumulated`() {
        val s = StopwatchState.restore("PAUSED", 7_000, 0, 1)
        assertEquals(7_000L, s.elapsedMs(1_000_000))
    }

    @Test
    fun `restore rejects garbage`() {
        assertEquals(idle, StopwatchState.restore(null, 5, 5, 5))
        assertEquals(idle, StopwatchState.restore("WHAT", 5, 5, 5))
        assertEquals(idle, StopwatchState.restore("IDLE", 5, 5, 5))
        assertEquals(0L, StopwatchState.restore("PAUSED", -9, 0, 1).elapsedMs(1))
    }

    @Test
    fun `clock going backwards never gives negative or loses accumulated`() {
        val run = idle.start(0).pause(5_000).resume(100_000)
        assertEquals(5_000L, run.elapsedMs(90_000))
        val restored = StopwatchState.restore("RUNNING", 5_000, 100_000, 50_000)
        assertEquals(StopwatchStatus.RUNNING, restored.status)
        assertEquals(5_000L, restored.elapsedMs(50_000))
        assertEquals(6_000L, restored.elapsedMs(51_000))
    }
}
