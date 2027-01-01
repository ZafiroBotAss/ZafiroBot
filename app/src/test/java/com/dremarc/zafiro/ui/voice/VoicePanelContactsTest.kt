package com.dremarc.zafiro.ui.voice

import com.dremarc.zafiro.voice.MessageChannel
import com.dremarc.zafiro.voice.VoiceCommand
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePanelContactsTest {
    @Test
    fun contactsAreNotAskedWhenThereIsNoCallOrMessage() {
        assertFalse(needsContactsPermission(null, hasPermission = false))
    }

    @Test
    fun aCallWithoutNumberAndWithoutPermissionAsks() {
        assertTrue(needsContactsPermission(VoiceCommand.Call("Ana"), hasPermission = false))
        assertTrue(needsContactsPermission(VoiceCommand.SendMessage(MessageChannel.SMS, "Ana", "hola"), hasPermission = false))
    }

    @Test
    fun aResolvedOrAlreadyAllowedCommandDoesNotAsk() {
        assertFalse(needsContactsPermission(VoiceCommand.Call("Ana", number = "123"), hasPermission = false))
        assertFalse(needsContactsPermission(VoiceCommand.Call("Ana"), hasPermission = true))
    }
}
