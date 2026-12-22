package com.dremarc.zafiro.wake

import com.dremarc.zafiro.data.voice.ListenDistance
import com.dremarc.zafiro.data.voice.NearFieldGate
import com.dremarc.zafiro.voice.VoiceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeLogicTest {

    @Test
    fun rmsOfSilenceAndFullScale() {
        assertEquals(SILENT_DB, rmsDb(ShortArray(1600)), 0.01f)
        val loud = ShortArray(1600) { if (it % 2 == 0) Short.MAX_VALUE else (-Short.MAX_VALUE).toShort() }
        assertEquals(0f, rmsDb(loud), 0.1f)
        assertEquals(SILENT_DB, rmsDb(ShortArray(0)), 0.01f)
    }

    /** El grifo de la palabra «Zafiro», con trozos de 100 ms. */
    private fun NearFieldGate.feed(db: Float): Boolean {
        offer(db, WakeSpec.FRAME_MS)
        return speaking
    }

    @Test
    fun gateOpensOnLoudSoundAndClosesAfterQuiet() {
        val gate = NearFieldGate(minDb = -50f, marginDb = 10f, hangoverMs = 300)
        repeat(10) { assertFalse(gate.feed(-65f)) }
        assertFalse("un solo golpe no basta", gate.feed(-30f))
        assertFalse(gate.feed(-65f))
        assertFalse(gate.feed(-65f))
        assertFalse(gate.feed(-30f))
        assertFalse(gate.feed(-30f))
        assertTrue(gate.feed(-30f))
        assertTrue(gate.feed(-65f))
        assertTrue(gate.feed(-65f))
        assertFalse(gate.feed(-65f))
    }

    @Test
    fun gateIgnoresSteadyBackgroundNoise() {
        val gate = NearFieldGate(ListenDistance.FAR)
        // Un ventilador constante: el ruido de fondo se aprende y el grifo no se abre.
        repeat(200) { assertFalse(gate.feed(-45f)) }
        assertTrue(gate.floorDb > -50f)
    }

    @Test
    fun gateNeedsMinimumLoudness() {
        val gate = NearFieldGate(minDb = -50f, marginDb = 10f)
        repeat(20) { gate.feed(-80f) }
        repeat(5) { assertFalse("muy bajito, aunque supere el fondo", gate.feed(-55f)) }
    }

    @Test
    fun matcherFindsTheWordWithoutCaseOrAccents() {
        assertTrue(WakeMatcher.matches("zafiro"))
        assertTrue(WakeMatcher.matches("Oye ZAFIRO"))
        assertTrue(WakeMatcher.matches("hola záfiro"))
        assertFalse(WakeMatcher.matches("[unk]"))
        assertFalse(WakeMatcher.matches("zafiros"))
        assertFalse(WakeMatcher.matches(""))
        assertFalse(WakeMatcher.matches(null))
    }

    @Test
    fun confirmNeedsTwoPartialsOrOneFinal() {
        val confirm = WakeConfirm(needed = 2)
        assertFalse(confirm.partial("zafiro"))
        assertTrue(confirm.partial("zafiro"))
        confirm.reset()
        assertFalse(confirm.partial("zafiro"))
        assertFalse(confirm.partial("[unk]"))
        assertFalse(confirm.partial("zafiro"))
        assertTrue(confirm.final("zafiro"))
        assertFalse(confirm.final("[unk]"))
    }

    @Test
    fun grammarOnlyHasTheWakePhrases() {
        assertTrue(WakeSpec.GRAMMAR.contains("\"zafiro\""))
        assertTrue(WakeSpec.GRAMMAR.contains("[unk]"))
        assertTrue("con señuelos", WakeSpec.GRAMMAR.contains("\"safari\""))
        assertEquals(1600, WakeSpec.FRAME_SAMPLES)
    }

    @Test
    fun handsFreeClosesAfterFiveSecondsOfSilence() {
        assertEquals(HandsFreeStep.WAIT, HandsFree.step(VoiceStatus.Listening, "", hasError = false, pending = false, quietForMs = 4_999))
        assertEquals(HandsFreeStep.CLOSE, HandsFree.step(VoiceStatus.Listening, "", hasError = false, pending = false, quietForMs = 5_000))
        assertEquals("mientras hablas no se cierra", HandsFreeStep.WAIT, HandsFree.step(VoiceStatus.Listening, "pon", false, false, 9_000))
    }

    @Test
    fun handsFreeClosesAfterTheAnswerByDefault() {
        assertEquals(HandsFreeStep.CLOSE, HandsFree.step(VoiceStatus.Idle, "", hasError = false, pending = false, quietForMs = 0))
        assertEquals(HandsFreeStep.WAIT, HandsFree.step(VoiceStatus.Speaking, "", false, false, 60_000))
    }

    @Test
    fun handsFreeKeepsTheConversationGoingWhenAsked() {
        assertEquals(HandsFreeStep.LISTEN_AGAIN, HandsFree.step(VoiceStatus.Idle, "", hasError = false, pending = false, quietForMs = 0, keepGoing = true))
        assertEquals(HandsFreeStep.WAIT, HandsFree.step(VoiceStatus.Speaking, "", false, false, 60_000))
        assertEquals(HandsFreeStep.WAIT, HandsFree.step(VoiceStatus.Thinking, "", false, false, 60_000))
    }

    @Test
    fun handsFreeClosesWhenNothingWasHeard() {
        assertEquals(HandsFreeStep.CLOSE, HandsFree.step(VoiceStatus.Idle, "", hasError = true, pending = false, quietForMs = 0))
        assertEquals(HandsFreeStep.CLOSE, HandsFree.step(VoiceStatus.Error, "", false, false, 0))
    }

    @Test
    fun handsFreeWaitsForConfirmationButNotForever() {
        assertEquals(HandsFreeStep.WAIT, HandsFree.step(VoiceStatus.Idle, "", hasError = false, pending = true, quietForMs = 1_000))
        assertEquals(HandsFreeStep.CLOSE, HandsFree.step(VoiceStatus.Idle, "", hasError = false, pending = true, quietForMs = 5_000))
    }

    @Test
    fun mutedMicNeedsSecondsOfDigitalSilence() {
        val detector = MutedMicDetector(neededSamples = 300)
        val zeros = ShortArray(100)
        assertFalse(detector.feed(zeros))
        assertFalse(detector.feed(zeros))
        assertTrue(detector.onlyZeros)
        assertTrue(detector.feed(zeros))
        assertTrue(detector.feed(zeros))
    }

    @Test
    fun aQuietRoomIsNotAMutedMic() {
        val detector = MutedMicDetector(neededSamples = 300)
        val quiet = ShortArray(100).also { it[99] = 1 }
        repeat(2) { detector.feed(ShortArray(100)) }
        assertFalse(detector.feed(quiet))
        assertFalse(detector.onlyZeros)
        repeat(2) { assertFalse(detector.feed(ShortArray(100))) }
    }

    @Test
    fun listeningResumesOnlyWhenEveryoneFinished() {
        val dictation = Any()
        val reading = Any()
        WakeWord.pause(dictation)
        WakeWord.pause(dictation)
        WakeWord.pause(reading)
        WakeWord.resume(dictation)
        assertEquals(setOf(reading), WakeWord.pauses.value)
        WakeWord.resume(reading)
        WakeWord.resume(reading)
        assertTrue(WakeWord.pauses.value.isEmpty())
    }
}
