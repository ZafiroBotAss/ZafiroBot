package com.dremarc.zafiro.domain.welcome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeStateTest {
    private val started = WelcomeState().markWelcomeSeen(true)

    @Test
    fun `starts with the list at 0 de 4 and the first step next`() {
        assertTrue(started.visible)
        assertEquals(0, started.count)
        assertEquals(WelcomeStep.RADAR, started.next)
        assertEquals("0 de 4", started.progressLabel())
    }

    @Test
    fun `steps can be done in any order and next is the first undone`() {
        val s = started.complete(WelcomeStep.REMINDER).complete(WelcomeStep.RADAR)
        assertEquals(WelcomeStep.SPEAK, s.next)
        assertEquals("2 de 4", s.progressLabel())
        assertEquals(s, s.complete(WelcomeStep.RADAR))
    }

    @Test
    fun `fourth step hides the list and leaves the finished card pending`() {
        val s = WelcomeStep.entries.reversed().fold(started) { acc, step -> acc.complete(step) }
        assertTrue(s.allDone)
        assertFalse(s.visible)
        assertTrue(s.finishedPending)
        assertNull(s.next)
        val seen = s.finishedCardSeen()
        assertFalse(seen.finishedPending)
        assertEquals(4, seen.count)
    }

    @Test
    fun `finishing after the X does not raise the finished card`() {
        val s = WelcomeStep.entries.fold(started.dismissList()) { acc, step -> acc.complete(step) }
        assertFalse(s.finishedPending)
        assertFalse(s.visible)
    }

    @Test
    fun `dismiss hides the list but keeps the progress`() {
        val s = started.complete(WelcomeStep.SPEAK).dismissList()
        assertFalse(s.visible)
        assertTrue(s.dismissed)
        assertEquals(1, s.count)
    }

    @Test
    fun `restart shows the list again at 0 de 4`() {
        val finished = WelcomeStep.entries.fold(started) { acc, step -> acc.complete(step) }
        val s = finished.restart()
        assertTrue(s.visible)
        assertTrue(s.welcomeSeen)
        assertEquals(0, s.count)
        assertFalse(s.finishedPending)
        assertEquals(WelcomeStep.RADAR, s.next)
        assertTrue(started.dismissList().restart().visible)
    }

    @Test
    fun `existing users get no list`() {
        val s = WelcomeState().markWelcomeSeen(false)
        assertTrue(s.welcomeSeen)
        assertFalse(s.visible)
    }

    @Test
    fun `encode and decode round trip`() {
        val s = started.complete(WelcomeStep.TYPE_APP).complete(WelcomeStep.SPEAK)
        assertEquals(s, WelcomeState.decode(s.encode()))
        val finished = WelcomeStep.entries.fold(started) { acc, step -> acc.complete(step) }
        assertEquals(finished, WelcomeState.decode(finished.encode()))
        assertEquals(WelcomeState(), WelcomeState.decode(WelcomeState().encode()))
    }

    @Test
    fun `decode ignores junk and unknown steps`() {
        assertEquals(WelcomeState(), WelcomeState.decode(null))
        assertEquals(WelcomeState(), WelcomeState.decode(""))
        assertEquals(WelcomeState(), WelcomeState.decode("¡¡basura!!"))
        val s = WelcomeState.decode("v=1;seen=1;list=1;done=RADAR,ALGO_NUEVO,,SPEAK;x")
        assertEquals(setOf(WelcomeStep.RADAR, WelcomeStep.SPEAK), s.done)
        assertTrue(s.welcomeSeen)
        assertTrue(s.visible)
    }

    @Test
    fun `shouldCountAsSeen only for fresh empty installs is false`() {
        assertFalse(WelcomeStart.shouldCountAsSeen(false, false, false, true))
        assertTrue(WelcomeStart.shouldCountAsSeen(true, false, false, true))
        assertTrue(WelcomeStart.shouldCountAsSeen(false, true, false, true))
        assertTrue(WelcomeStart.shouldCountAsSeen(false, false, true, true))
        assertTrue(WelcomeStart.shouldCountAsSeen(false, false, false, false))
        assertTrue(WelcomeStart.isFreshInstall(5L, 5L))
        assertFalse(WelcomeStart.isFreshInstall(5L, 9L))
    }

    @Test
    fun `phrases exist for steps b c d`() {
        assertNull(WelcomeTexts.phrase(WelcomeStep.RADAR))
        assertEquals("pon un temporizador de un minuto", WelcomeTexts.phrase(WelcomeStep.SPEAK))
        assertEquals("recuérdame tomar agua en 10 minutos", WelcomeTexts.phrase(WelcomeStep.REMINDER))
        assertEquals("abre YouTube", WelcomeTexts.phrase(WelcomeStep.TYPE_APP))
    }
}
