package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechRecognizersTest {
    private val own = "com.dremarc.zafiro"

    @Test
    fun ownOrMissingDefaultCountsAsOurs() {
        assertTrue(SpeechRecognizers.isOurs("$own/.system.ZafiroRecognitionStub", own))
        assertTrue(SpeechRecognizers.isOurs(null, own))
        assertTrue(SpeechRecognizers.isOurs(" ", own))
        assertFalse(SpeechRecognizers.isOurs("com.google.android.tts/.Service", own))
    }

    @Test
    fun pickSkipsOurStubAndPrefersGoogle() {
        val stub = own to "Stub"
        val other = "com.otro" to "Otro"
        val google = "com.google.android.tts" to "Google"

        assertEquals(google, SpeechRecognizers.pick(listOf(stub, other, google), own))
        assertEquals(other, SpeechRecognizers.pick(listOf(stub, other), own))
        assertNull(SpeechRecognizers.pick(listOf(stub), own))
    }
}
