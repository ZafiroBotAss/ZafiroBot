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

    @Test
    fun `skip counts toward the total but is not done`() {
        val s = started.skip(WelcomeStep.REMINDER)
        assertEquals(1, s.count)
        assertTrue(WelcomeStep.REMINDER !in s.done)
        assertEquals(setOf(WelcomeStep.REMINDER), s.skipped)
        assertEquals("1 de 4", s.progressLabel())
        assertEquals(WelcomeStep.RADAR, s.next)
        assertEquals(WelcomeStep.SPEAK, s.skip(WelcomeStep.RADAR).next)
        assertEquals(s, s.skip(WelcomeStep.REMINDER))
    }

    @Test
    fun `skipping the last unresolved step finishes the list`() {
        val s = started.complete(WelcomeStep.RADAR).complete(WelcomeStep.SPEAK).skip(WelcomeStep.REMINDER).skip(WelcomeStep.TYPE_APP)
        assertTrue(s.allDone)
        assertFalse(s.visible)
        assertTrue(s.finishedPending)
        assertNull(s.next)
        assertEquals(2, s.done.size)
    }

    @Test
    fun `doing a skipped step for real moves it to done and a done step cannot be skipped`() {
        val s = started.skip(WelcomeStep.RADAR).complete(WelcomeStep.RADAR)
        assertTrue(WelcomeStep.RADAR in s.done)
        assertTrue(s.skipped.isEmpty())
        assertEquals(1, s.count)
        assertEquals(s, s.skip(WelcomeStep.RADAR))
    }

    @Test
    fun `restart clears skipped steps`() {
        assertTrue(started.skip(WelcomeStep.SPEAK).restart().skipped.isEmpty())
    }

    @Test
    fun `skipped steps round trip and old saved states without skip still decode`() {
        val s = started.complete(WelcomeStep.RADAR).skip(WelcomeStep.SPEAK)
        assertEquals(s, WelcomeState.decode(s.encode()))
        val old = WelcomeState.decode("v=1;seen=1;list=1;fin=0;dis=0;done=RADAR,SPEAK")
        assertEquals(setOf(WelcomeStep.RADAR, WelcomeStep.SPEAK), old.done)
        assertTrue(old.skipped.isEmpty())
        assertTrue(old.visible)
        val odd = WelcomeState.decode("v=1;seen=1;list=1;done=RADAR;skip=RADAR,NADA,SPEAK;futuro=1")
        assertEquals(setOf(WelcomeStep.SPEAK), odd.skipped)
        assertEquals(2, odd.count)
    }

    @Test
    fun `failure texts exist for every step and unknown reasons become generic`() {
        WelcomeStep.entries.forEach { step ->
            assertTrue(WelcomeTexts.defaultFailure(step) in WelcomeTexts.failureReasons)
        }
        assertEquals(WelcomeTexts.FAIL_GENERIC, WelcomeTexts.knownReason("texto suelto"))
        assertEquals(WelcomeTexts.FAIL_MIC, WelcomeTexts.knownReason(WelcomeTexts.FAIL_MIC))
    }

    @Test
    fun `failure log keeps the last failure per step and clears it`() {
        var m = emptyMap<WelcomeStep, WelcomeFailure>()
        m = WelcomeFailures.report(m, WelcomeStep.SPEAK, WelcomeTexts.FAIL_SPEAK)
        m = WelcomeFailures.report(m, WelcomeStep.SPEAK, WelcomeTexts.FAIL_MIC)
        assertEquals(WelcomeFailure(WelcomeStep.SPEAK, WelcomeTexts.FAIL_MIC), m[WelcomeStep.SPEAK])
        assertEquals(1, m.size)
        m = WelcomeFailures.report(m, WelcomeStep.RADAR, "???")
        assertEquals(WelcomeTexts.FAIL_GENERIC, m[WelcomeStep.RADAR]?.reason)
        m = WelcomeFailures.clear(m, WelcomeStep.SPEAK)
        assertNull(m[WelcomeStep.SPEAK])
        assertEquals(m, WelcomeFailures.clear(m, WelcomeStep.SPEAK))
    }
}
