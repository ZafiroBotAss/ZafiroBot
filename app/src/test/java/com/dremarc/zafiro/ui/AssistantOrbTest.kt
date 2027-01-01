package com.dremarc.zafiro.ui

import com.dremarc.zafiro.ui.anim.ORB_LISTEN_GAIN
import com.dremarc.zafiro.ui.anim.ORB_ROOM
import com.dremarc.zafiro.ui.anim.OrbMode
import com.dremarc.zafiro.ui.anim.orbIdleScale
import com.dremarc.zafiro.ui.anim.orbSpeakingScale
import com.dremarc.zafiro.ui.anim.orbTargets
import com.dremarc.zafiro.ui.anim.orbThinkingScale
import com.dremarc.zafiro.voice.VoiceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantOrbTest {
    private val samples = (0..200).map { it / 200f }

    @Test fun statusMapsToMode() {
        assertEquals(OrbMode.Idle, orbTargets(VoiceStatus.Idle).mode)
        assertEquals(OrbMode.Listening, orbTargets(VoiceStatus.Listening).mode)
        assertEquals(OrbMode.Thinking, orbTargets(VoiceStatus.Thinking).mode)
        assertEquals(OrbMode.Speaking, orbTargets(VoiceStatus.Speaking).mode)
        assertEquals(OrbMode.Error, orbTargets(VoiceStatus.Error).mode)
    }

    @Test fun fishSpinOnlyWhileListeningOrThinking() {
        val spinning = setOf(VoiceStatus.Listening, VoiceStatus.Thinking)
        VoiceStatus.values().forEach { assertEquals(it in spinning, orbTargets(it).spins) }
    }

    @Test fun errorIsTintedAndListeningFollowsMic() {
        assertTrue(orbTargets(VoiceStatus.Error).error)
        assertFalse(orbTargets(VoiceStatus.Idle).error)
        assertTrue(orbTargets(VoiceStatus.Listening).listening)
        assertFalse(orbTargets(VoiceStatus.Speaking).listening)
    }

    @Test fun blendWeightsMatchState() {
        assertEquals(1f, orbTargets(VoiceStatus.Thinking).thinking, 0f)
        assertEquals(1f, orbTargets(VoiceStatus.Speaking).speaking, 0f)
        assertEquals(0f, orbTargets(VoiceStatus.Idle).thinking + orbTargets(VoiceStatus.Idle).speaking, 0f)
    }

    @Test fun idleScaleWithinBounds() {
        samples.forEach { assertTrue(orbIdleScale(it) in 0.999f..1.0401f) }
        assertEquals(1.04f, orbIdleScale(0.5f), 1e-4f)
    }

    @Test fun thinkingScaleWithinBounds() {
        samples.forEach { assertTrue(orbThinkingScale(it) in 0.999f..1.0601f) }
        assertEquals(1.06f, orbThinkingScale(0.5f), 1e-4f)
    }

    @Test fun speakingScaleWithinBoundsAndPeaks() {
        samples.forEach { assertTrue(orbSpeakingScale(it) in 0.999f..1.0851f) }
        assertEquals(1.085f, orbSpeakingScale(28f / 54f), 1e-4f)
    }

    @Test fun pulsesArePeriodic() {
        listOf(0.0f, 0.13f, 0.37f, 0.5f, 0.82f).forEach {
            assertEquals(orbIdleScale(it), orbIdleScale(it + 1f), 1e-3f)
            assertEquals(orbThinkingScale(it), orbThinkingScale(it + 2f), 1e-3f)
            assertEquals(orbSpeakingScale(it), orbSpeakingScale(it + 1f), 1e-3f)
        }
    }

    /** Ni el latido más grande saca a los peces de su sitio. */
    @Test fun fishStayInsideTheirBox() {
        samples.forEach { p ->
            assertTrue(orbIdleScale(p) * (1f + ORB_LISTEN_GAIN) <= ORB_ROOM)
            assertTrue(orbThinkingScale(p) <= ORB_ROOM)
            assertTrue(orbSpeakingScale(p) <= ORB_ROOM)
        }
    }
}
