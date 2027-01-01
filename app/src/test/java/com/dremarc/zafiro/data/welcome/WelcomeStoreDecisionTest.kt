package com.dremarc.zafiro.data.welcome

import com.dremarc.zafiro.domain.welcome.WelcomeState
import com.dremarc.zafiro.domain.welcome.WelcomeStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeStoreDecisionTest {
    private fun signals(chats: Boolean = false, pending: Boolean = false, settings: Boolean = false, fresh: Boolean = true) =
        { WelcomeSignals(chats, pending, settings, fresh) }

    @Test
    fun `fresh install with nothing saved shows the welcome`() {
        val s = initialWelcomeState(null, signals())
        assertFalse(s.welcomeSeen)
        assertFalse(s.listShown)
    }

    @Test
    fun `existing data or an update counts as seen without list`() {
        listOf(signals(chats = true), signals(pending = true), signals(settings = true), signals(fresh = false)).forEach {
            val s = initialWelcomeState(null, it)
            assertTrue(s.welcomeSeen)
            assertFalse(s.listShown)
        }
    }

    @Test
    fun `stored state wins and signals are not read`() {
        val stored = WelcomeState().markWelcomeSeen(true).complete(WelcomeStep.RADAR).encode()
        val s = initialWelcomeState(stored) { error("must not be read") }
        assertTrue(s.listShown)
        assertEquals(setOf(WelcomeStep.RADAR), s.done)
    }

    @Test
    fun `corrupt stored text gives the initial state`() {
        assertEquals(WelcomeState(), initialWelcomeState("???") { error("no") })
    }

    @Test
    fun `fixed answers are skipped with attachments or without a guide state`() {
        val state = WelcomeState().markWelcomeSeen(true)
        assertTrue(WelcomeChat.fixedAnswer("ayuda", false, state) != null)
        assertEquals(null, WelcomeChat.fixedAnswer("ayuda", true, state))
        assertEquals(null, WelcomeChat.fixedAnswer("ayuda", false, null))
        assertEquals(null, WelcomeChat.fixedAnswer("ayúdame con mi tarea", false, state))
        assertEquals(null, WelcomeChat.fixedAnswer("qué puedes hacer con harina y huevos", false, state))
    }
}
