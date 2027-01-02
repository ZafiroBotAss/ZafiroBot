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
    fun offlineOrderPutsOfflineEnginesBeforeTheSystemForEveryChoice() {
        val S = SpeechEngine.SYSTEM; val P = SpeechEngine.PHONE_OFFLINE; val V = SpeechEngine.VOSK
        for (choice in SpeechChoice.entries) {
            // Todo listo.
            val all = SpeechEnginePlan.order(choice, 34, onDeviceAvailable = true, voskReady = true, online = false)
            assertEquals(S, all.last())
            assertEquals(setOf(P, V), all.dropLast(1).toSet())
            // Solo el del teléfono / solo Vosk / ninguno.
            assertEquals(listOf(P, S), SpeechEnginePlan.order(choice, 34, true, false, online = false))
            assertEquals(listOf(V, S), SpeechEnginePlan.order(choice, 34, false, true, online = false))
            assertEquals(listOf(S), SpeechEnginePlan.order(choice, 34, false, false, online = false))
            // Android 11: sin reconocedor del teléfono.
            assertEquals(listOf(V, S), SpeechEnginePlan.order(choice, 30, true, true, online = false))
        }
        assertEquals(listOf(P, V, S), SpeechEnginePlan.order(SpeechChoice.SYSTEM, 34, true, true, online = false))
        assertEquals(listOf(P, V, S), SpeechEnginePlan.order(SpeechChoice.PHONE_OFFLINE, 34, true, true, online = false))
        assertEquals(listOf(V, P, S), SpeechEnginePlan.order(SpeechChoice.VOSK, 34, true, true, online = false))
    }

    @Test
    fun onlineDefaultsToTrueAndKeepsSystemAlone() {
        assertEquals(
            SpeechEnginePlan.order(SpeechChoice.SYSTEM, 34, true, true),
            SpeechEnginePlan.order(SpeechChoice.SYSTEM, 34, true, true, online = true),
        )
        assertEquals(listOf(SpeechEngine.SYSTEM), SpeechEnginePlan.order(SpeechChoice.SYSTEM, 34, true, true, online = true))
    }

    @Test
    fun networkErrorsAreRecognised() {
        listOf(1, 2, 4, 11).forEach { assertTrue(SpeechEnginePlan.isNetworkError(it)) }
        listOf(3, 5, 6, 7, 9, 12, 13).forEach { assertFalse(SpeechEnginePlan.isNetworkError(it)) }
    }

    @Test
    fun systemNetworkErrorFallsThroughToOfflineEnginesEvenWhenSystemWasChosen() {
        val sys = listOf(SpeechEngine.SYSTEM)
        assertEquals(
            listOf(SpeechEngine.PHONE_OFFLINE, SpeechEngine.VOSK),
            SpeechEnginePlan.rescueAfterNetworkError(sys, SpeechEngine.SYSTEM, SpeechEnginePlan.ERROR_NETWORK, false, 34, true, true),
        )
        assertEquals(
            listOf(SpeechEngine.VOSK),
            SpeechEnginePlan.rescueAfterNetworkError(sys, SpeechEngine.SYSTEM, SpeechEnginePlan.ERROR_NETWORK_TIMEOUT, false, 30, true, true),
        )
        // Nada que probar: vacío.
        assertTrue(SpeechEnginePlan.rescueAfterNetworkError(sys, SpeechEngine.SYSTEM, 2, false, 34, false, false).isEmpty())
        // Ya estaban en el orden (sin internet desde el principio): no se repiten.
        val full = listOf(SpeechEngine.PHONE_OFFLINE, SpeechEngine.VOSK, SpeechEngine.SYSTEM)
        assertTrue(SpeechEnginePlan.rescueAfterNetworkError(full, SpeechEngine.SYSTEM, 2, false, 34, true, true).isEmpty())
        // Si ya oyó algo, o el error no es de red, o no era el del sistema: nada.
        assertTrue(SpeechEnginePlan.rescueAfterNetworkError(sys, SpeechEngine.SYSTEM, 2, true, 34, true, true).isEmpty())
        assertTrue(SpeechEnginePlan.rescueAfterNetworkError(sys, SpeechEngine.SYSTEM, SpeechEnginePlan.ERROR_NO_MATCH, false, 34, true, true).isEmpty())
        assertTrue(SpeechEnginePlan.rescueAfterNetworkError(sys, SpeechEngine.VOSK, 2, false, 34, true, true).isEmpty())
    }

    @Test
    fun picksTheInstalledSpanishVariant() {
        assertEquals("es-ES", SpeechEnginePlan.installedTag(listOf("en-US", "es-ES"), "es-PE"))
        assertEquals("es-PE", SpeechEnginePlan.installedTag(listOf("es-ES", "es-PE"), "es-pe"))
        assertEquals("es-US", SpeechEnginePlan.installedTag(listOf("es_US"), "es"))
        assertNull(SpeechEnginePlan.installedTag(listOf("en-US"), "es-PE"))
        assertNull(SpeechEnginePlan.installedTag(emptyList(), "es-PE"))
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
