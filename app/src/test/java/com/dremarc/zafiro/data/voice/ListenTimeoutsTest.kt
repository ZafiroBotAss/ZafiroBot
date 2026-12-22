package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenTimeoutsTest {
    @Test fun plainCommandIsShorterThanTheOldFixedValues() {
        val t = ListenTimeouts.choose(confirming = false, dictating = false)
        assertEquals(ListenTimeouts.COMMAND, t)
        assertTrue(t.completeSilenceMs < 1_500L)
        assertTrue(t.possiblyCompleteMs < 1_200L)
        assertTrue(t.minimumLengthMs < 1_200L)
    }

    @Test fun confirmationIsTheShortest() {
        val t = ListenTimeouts.choose(confirming = true, dictating = false)
        assertTrue(t.completeSilenceMs < ListenTimeouts.COMMAND.completeSilenceMs)
    }

    @Test fun dictationIsNeverCutSoonerThanTheOldValues() {
        val t = ListenTimeouts.choose(confirming = false, dictating = true)
        assertTrue(t.completeSilenceMs >= 1_500L)
        assertTrue(t.possiblyCompleteMs >= 1_200L)
        assertTrue(t.minimumLengthMs >= 1_200L)
    }

    @Test fun dictationWinsOverConfirmation() =
        assertEquals(ListenTimeouts.DICTATION, ListenTimeouts.choose(confirming = true, dictating = true))

    @Test fun everyModeKeepsPossiblyCompleteBelowComplete() {
        for (mode in ListenMode.entries) {
            val t = ListenTimeouts.forMode(mode)
            assertTrue(t.possiblyCompleteMs <= t.completeSilenceMs)
            assertTrue(t.minimumLengthMs <= t.possiblyCompleteMs + 300L)
        }
    }
}
