package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechEngineTest {

    @Test
    fun systemChoiceUsesOnlyTheSystem() {
        assertEquals(listOf(SpeechEngine.SYSTEM), SpeechEnginePlan.order(SpeechChoice.SYSTEM, 34, onDeviceAvailable = true, voskReady = true))
    }

    @Test
    fun offlineChoicesKeepTheSystemAsLastResort() {
        assertEquals(
            listOf(SpeechEngine.PHONE_OFFLINE, SpeechEngine.VOSK, SpeechEngine.SYSTEM),
            SpeechEnginePlan.order(SpeechChoice.PHONE_OFFLINE, 34, onDeviceAvailable = true, voskReady = true),
        )
        assertEquals(
            listOf(SpeechEngine.VOSK, SpeechEngine.PHONE_OFFLINE, SpeechEngine.SYSTEM),
            SpeechEnginePlan.order(SpeechChoice.VOSK, 34, onDeviceAvailable = true, voskReady = true),
        )
    }

    @Test
    fun skipsEnginesThatAreNotReady() {
        // Android 11: no hay reconocedor del teléfono sin conexión.
        assertEquals(listOf(SpeechEngine.SYSTEM), SpeechEnginePlan.order(SpeechChoice.PHONE_OFFLINE, 30, onDeviceAvailable = true, voskReady = false))
        // Vosk elegido pero sin bajar.
        assertEquals(listOf(SpeechEngine.SYSTEM), SpeechEnginePlan.order(SpeechChoice.VOSK, 34, onDeviceAvailable = false, voskReady = false))
    }

    @Test
    fun fallsBackOnlyWhenTheEngineFailed() {
        assertTrue(SpeechEnginePlan.shouldFallBack(SpeechEnginePlan.ERROR_CLIENT, heardSomething = false))
        assertTrue(SpeechEnginePlan.shouldFallBack(13, heardSomething = false)) // idioma no disponible
        assertFalse(SpeechEnginePlan.shouldFallBack(SpeechEnginePlan.ERROR_NO_MATCH, heardSomething = false))
        assertFalse(SpeechEnginePlan.shouldFallBack(SpeechEnginePlan.ERROR_SPEECH_TIMEOUT, heardSomething = false))
        assertFalse(SpeechEnginePlan.shouldFallBack(SpeechEnginePlan.ERROR_INSUFFICIENT_PERMISSIONS, heardSomething = false))
        // Si ya oyó algo no se vuelve a empezar con otro motor.
        assertFalse(SpeechEnginePlan.shouldFallBack(SpeechEnginePlan.ERROR_CLIENT, heardSomething = true))
    }

    @Test
    fun comparesOnlyTheLanguage() {
        assertTrue(SpeechEnginePlan.languageMatches(listOf("en-US", "es-US"), "es-PE"))
        assertTrue(SpeechEnginePlan.languageMatches(listOf("es_ES"), "es"))
        assertFalse(SpeechEnginePlan.languageMatches(listOf("en-US"), "es-PE"))
        assertTrue(SpeechEnginePlan.voskSpeaks("es-PE"))
        assertFalse(SpeechEnginePlan.voskSpeaks("pt-BR"))
    }

    @Test
    fun readsVoskResults() {
        assertEquals("hola zafiro", VoskText.partial("""{ "partial" : "hola zafiro" }"""))
        assertEquals("pon música", VoskText.final("""{"text": " pon música "}"""))
        assertNull(VoskText.final("""{"text": ""}"""))
        assertNull(VoskText.partial("no es json"))
        assertNull(VoskText.final(null))
    }

    @Test
    fun unzipsOnlyInsideTheModelFolder() {
        assertEquals("am/final.mdl", VoskSpec.safeRelativePath("vosk-model-small-es-0.42/am/final.mdl"))
        assertNull(VoskSpec.safeRelativePath("vosk-model-small-es-0.42/"))
        assertNull(VoskSpec.safeRelativePath("vosk-model-small-es-0.42/../../shared_prefs/x.xml"))
        assertNull(VoskSpec.safeRelativePath("../evil"))
        assertEquals("conf/mfcc.conf", VoskSpec.safeRelativePath("/m\\conf\\mfcc.conf"))
    }

    @Test
    fun modelNeedsItsKeyFiles() {
        assertTrue(VoskSpec.complete(setOf("am/final.mdl", "conf/mfcc.conf", "graph/HCLr.fst")))
        assertFalse(VoskSpec.complete(setOf("am/final.mdl", "conf/mfcc.conf")))
        assertFalse(VoskSpec.complete(setOf("conf/mfcc.conf", "graph/HCLr.fst")))
    }
}
