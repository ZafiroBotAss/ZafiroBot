package com.dremarc.zafiro.data.welcome

import com.dremarc.zafiro.domain.welcome.WelcomeStep
import com.dremarc.zafiro.voice.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WelcomeHooksTest {
    private val timer = VoiceCommand.SetTimer(60)
    private val open = VoiceCommand.OpenApp("youtube")

    @Test
    fun `spoken action that went well ticks speak`() {
        assertEquals(WelcomeStep.SPEAK, WelcomeHooks.stepFor(true, timer, typed = false))
        assertEquals(WelcomeStep.SPEAK, WelcomeHooks.stepFor(true, open, typed = false))
    }

    @Test
    fun `typed command never ticks speak`() {
        assertNull(WelcomeHooks.stepFor(true, timer, typed = true))
        assertEquals(WelcomeStep.TYPE_APP, WelcomeHooks.stepFor(true, open, typed = true))
    }

    @Test
    fun `failures replies and unknown do not tick`() {
        assertNull(WelcomeHooks.stepFor(false, timer, typed = false))
        assertNull(WelcomeHooks.stepFor(false, open, typed = true))
        assertNull(WelcomeHooks.stepFor(true, VoiceCommand.Reply("hola"), typed = false))
        assertNull(WelcomeHooks.stepFor(true, VoiceCommand.Unknown("x"), typed = false))
        assertNull(WelcomeHooks.stepFor(true, null, typed = false))
    }
}
