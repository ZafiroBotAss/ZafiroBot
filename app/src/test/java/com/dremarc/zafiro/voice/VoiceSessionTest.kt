package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSessionTest {
    @Test
    fun closedPanelNeverOpensTheMic() {
        assertFalse(VoiceSession.canListen(panelClosed = true))
        assertFalse(VoiceSession.canArmBargeIn(listenAfter = false, panelClosed = true, available = true))
        assertTrue(VoiceSession.canArmBargeIn(listenAfter = false, panelClosed = false, available = true))
        assertFalse(VoiceSession.canArmBargeIn(listenAfter = true, panelClosed = false, available = true))
    }

    @Test
    fun closingNeverLeavesItListening() {
        assertEquals(VoiceStatus.Idle, VoiceSession.statusOnClose(VoiceStatus.Listening))
        assertEquals(VoiceStatus.Idle, VoiceSession.statusOnClose(VoiceStatus.Error))
        assertEquals(VoiceStatus.Speaking, VoiceSession.statusOnClose(VoiceStatus.Speaking))
    }
}
