package com.dremarc.zafiro.ui.anim

import org.junit.Assert.assertEquals
import org.junit.Test

class ActionModeTest {

    @Test
    fun streamingAlwaysStops() {
        assertEquals(ActionMode.Stop, actionModeFor(isStreaming = true, canSend = false))
        assertEquals(ActionMode.Stop, actionModeFor(isStreaming = true, canSend = true))
    }

    @Test
    fun sendsWhenThereIsContent() {
        assertEquals(ActionMode.Send, actionModeFor(isStreaming = false, canSend = true))
    }

    @Test
    fun fallsBackToMicWhenIdleAndEmpty() {
        assertEquals(ActionMode.Mic, actionModeFor(isStreaming = false, canSend = false))
    }
}
