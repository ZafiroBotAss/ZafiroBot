package com.dremarc.zafiro.wake

import com.dremarc.zafiro.voice.VoiceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeRouteTest {
    @Test
    fun orbWaitsForTheFirstListenBeforeClosing() {
        assertEquals(OrbStep.WAIT, OrbSession.step(VoiceStatus.Idle, "", false, false, 300, started = false))
        assertEquals(OrbStep.CLOSE, OrbSession.step(VoiceStatus.Idle, "", false, false, WakeSpec.SILENCE_CLOSE_MS, started = false))
        assertEquals(OrbStep.CLOSE, OrbSession.step(VoiceStatus.Error, "", true, false, 0, started = false))
    }

    @Test
    fun orbOnlyWithPermissionAndSwitch() {
        assertEquals(WakeRoute.ORB, WakeRouting.route(true, true, true))
        assertEquals(WakeRoute.ASSISTANT_PANEL, WakeRouting.route(true, false, true))
        assertEquals(WakeRoute.ASSISTANT_PANEL, WakeRouting.route(false, true, true))
        assertEquals(WakeRoute.DIRECT_PANEL, WakeRouting.route(true, false, false))
        assertEquals(WakeRoute.NOTIFICATION, WakeRouting.route(false, true, false))
        assertEquals(WakeRoute.NOTIFICATION, WakeRouting.route(false, false, false))
    }

    @Test
    fun captionIsShortAndSingleLine() {
        val long = "uno\ndos " + "x".repeat(200)
        val caption = OrbCaption.truncate(long)
        assertEquals(OrbCaption.MAX_CHARS, caption.length)
        assertTrue(caption.endsWith("…"))
        assertTrue('\n' !in caption)
        assertEquals("hola", OrbCaption.truncate("  hola  "))
    }

    @Test
    fun captionPicksWhatMatters() {
        assertEquals("oído", OrbCaption.of(VoiceStatus.Listening, "oído", "viejo", null))
        assertEquals("respuesta", OrbCaption.of(VoiceStatus.Speaking, "oído", "respuesta", null))
        assertEquals("fallo", OrbCaption.of(VoiceStatus.Error, "oído", "", "fallo"))
        assertEquals("oído", OrbCaption.of(VoiceStatus.Idle, "oído", "", null))
    }

    @Test
    fun orbHandsOverConfirmationsToThePanel() {
        assertEquals(OrbStep.HAND_OVER, OrbSession.step(VoiceStatus.Idle, "", false, true, 0))
        assertEquals(OrbStep.WAIT, OrbSession.step(VoiceStatus.Speaking, "x", false, false, 0))
        assertEquals(OrbStep.CLOSE, OrbSession.step(VoiceStatus.Idle, "x", false, false, 0))
        assertEquals(OrbStep.LISTEN_AGAIN, OrbSession.step(VoiceStatus.Idle, "x", false, false, 0, keepGoing = true))
        assertEquals(OrbStep.CLOSE, OrbSession.step(VoiceStatus.Listening, "", false, false, 6_000))
        assertEquals(OrbStep.CLOSE, OrbSession.step(VoiceStatus.Error, "", true, false, 0))
    }
}
