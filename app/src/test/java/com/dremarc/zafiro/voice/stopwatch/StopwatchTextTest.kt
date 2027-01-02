package com.dremarc.zafiro.voice.stopwatch

import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchTextTest {
    @Test
    fun `spoken elapsed`() {
        assertEquals("0 segundos", StopwatchText.elapsed(0))
        assertEquals("1 segundo", StopwatchText.elapsed(1_000))
        assertEquals("59 segundos", StopwatchText.elapsed(59_999))
        assertEquals("1 minuto y 1 segundo", StopwatchText.elapsed(61_000))
        assertEquals("1 hora, 2 minutos y 3 segundos", StopwatchText.elapsed(3_723_000))
        assertEquals("0 segundos", StopwatchText.elapsed(-5))
    }

    @Test
    fun `clock for notification`() {
        assertEquals("0:00", StopwatchText.clock(0))
        assertEquals("1:01", StopwatchText.clock(61_000))
        assertEquals("1:02:03", StopwatchText.clock(3_723_000))
    }
}
