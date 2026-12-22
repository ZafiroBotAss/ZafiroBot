package com.dremarc.zafiro.wake

import com.dremarc.zafiro.data.voice.NearFieldGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaGuardTest {
    @Test
    fun grammarMustMatchExactly() {
        assertTrue(GrammarMatch.exact("zafiro"))
        assertTrue(GrammarMatch.exact(" Oye  Zafiro "))
        assertTrue(GrammarMatch.exact("hola zafiro"))
        assertFalse(GrammarMatch.exact("zafiro abre whatsapp"))
        assertFalse(GrammarMatch.exact("el zafiro azul"))
        assertFalse(GrammarMatch.exact("[unk]"))
        assertFalse(GrammarMatch.exact(null))
    }

    @Test
    fun marginRisesWhileMediaPlays() {
        val guard = MediaGuard()
        assertEquals(0f, guard.extraMarginDb(false, 0L), 0f)
        assertEquals(MediaGuard.MEDIA_EXTRA_MARGIN_DB, guard.extraMarginDb(true, 0L), 0f)
        assertEquals(0, guard.extraStartMs(false))
        assertTrue(guard.extraStartMs(true) > 0)
    }

    @Test
    fun mediaRequiresExactFinalWithOnset() {
        val guard = MediaGuard()
        assertTrue(guard.accept(true, exactGrammar = true, onset = true, isFinal = true, now = 0))
        assertFalse(guard.accept(true, exactGrammar = false, onset = true, isFinal = true, now = 0))
        assertFalse(guard.accept(true, exactGrammar = true, onset = false, isFinal = true, now = 0))
        assertFalse(guard.accept(true, exactGrammar = true, onset = true, isFinal = false, now = 0))
        assertTrue(guard.accept(false, exactGrammar = false, onset = false, isFinal = false, now = 0))
    }

    @Test
    fun falseTriggerRaisesMarginForSixtySecondsAndBlocksRetrigger() {
        val guard = MediaGuard()
        guard.onTrigger(true)
        guard.onSessionEnd(heardCommand = false, now = 1_000L)
        assertEquals(1, guard.falseTriggers())
        assertEquals(MediaGuard.PENALTY_STEP_DB, guard.extraMarginDb(false, 1_001L), 0f)
        assertEquals(
            MediaGuard.MEDIA_EXTRA_MARGIN_DB + MediaGuard.PENALTY_STEP_DB,
            guard.extraMarginDb(true, 30_000L),
            0f,
        )
        assertEquals(0f, guard.extraMarginDb(false, 1_000L + MediaGuard.PENALTY_MS), 0f)
        assertFalse(guard.accept(true, true, true, true, 2_000L))
        assertTrue(guard.accept(true, true, true, true, 1_000L + MediaGuard.COOLDOWN_MS))
    }

    @Test
    fun noCooldownWhenFalseTriggerHadNoMedia() {
        val guard = MediaGuard()
        guard.onTrigger(false)
        guard.onSessionEnd(heardCommand = false, now = 1_000L)
        assertTrue(guard.accept(false, true, true, true, 1_001L))
        assertTrue(guard.accept(true, true, true, true, 1_001L))
    }

    @Test
    fun cooldownFromMediaTriggerDoesNotBlockQuietRoom() {
        val guard = MediaGuard()
        guard.onTrigger(true)
        guard.onSessionEnd(heardCommand = false, now = 1_000L)
        assertFalse(guard.accept(true, true, true, true, 2_000L))
        assertTrue(guard.accept(false, false, false, false, 2_000L))
    }

    @Test
    fun falseCountHalvesAfterFiveMinutes() {
        val guard = MediaGuard()
        repeat(4) { guard.onTrigger(true); guard.onSessionEnd(false, 1_000L) }
        assertEquals(4, guard.falseTriggers())
        guard.onTrigger(true)
        guard.onSessionEnd(false, 1_000L + MediaGuard.DECAY_MS)
        assertEquals(3, guard.falseTriggers())
        guard.onSessionEnd(false, 1_000L + 10 * MediaGuard.DECAY_MS)
        assertEquals(1, guard.falseTriggers())
    }

    @Test
    fun penaltyGrowsAndIsCapped() {
        val guard = MediaGuard()
        repeat(6) { guard.onSessionEnd(false, 0L) }
        assertEquals(MediaGuard.PENALTY_STEP_DB * MediaGuard.MAX_STEPS, guard.extraMarginDb(false, 1L), 0f)
    }

    @Test
    fun realCommandClearsPenalty() {
        val guard = MediaGuard()
        guard.onSessionEnd(false, 0L)
        guard.onSessionEnd(true, 100L)
        assertEquals(0, guard.falseTriggers())
        assertEquals(0f, guard.extraMarginDb(false, 200L), 0f)
        assertTrue(guard.accept(false, true, true, true, 200L))
    }

    @Test
    fun micSourcePrefersCommunicationWhenEchoCancelerExists() {
        assertEquals(MicSourceChoice.VOICE_COMMUNICATION, MicSourcePlan.candidates(true).first())
        assertEquals(MicSourceChoice.VOICE_RECOGNITION, MicSourcePlan.candidates(false).first())
        assertEquals(2, MicSourcePlan.candidates(true).size)
    }

    @Test
    fun steadyLoudSourceDoesNotKeepGateOpenInMediaMode() {
        fun run(media: Boolean): Boolean {
            val gate = NearFieldGate(minDb = -50f, marginDb = 10f)
            repeat(50) { gate.offer(-70f, 100) }
            if (media) gate.adjust(MediaGuard.MEDIA_EXTRA_MARGIN_DB, MediaGuard.MEDIA_EXTRA_START_MS, true)
            repeat(100) { gate.offer(-30f, 100) }
            return gate.speaking
        }
        assertFalse(run(true))
    }

    @Test
    fun mediaModeNeedsLouderAndLongerVoice() {
        val gate = NearFieldGate(minDb = -50f, marginDb = 10f)
        repeat(50) { gate.offer(-70f, 100) }
        gate.adjust(MediaGuard.MEDIA_EXTRA_MARGIN_DB, MediaGuard.MEDIA_EXTRA_START_MS, true)
        repeat(10) { gate.offer(-55f, 100) }
        assertFalse(gate.speaking)
        repeat(2) { gate.offer(-40f, 100) }
        assertFalse(gate.speaking)
        repeat(3) { gate.offer(-40f, 100) }
        assertTrue(gate.speaking)
    }
}
