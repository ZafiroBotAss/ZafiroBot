package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppMatcherTest {
    private val apps = listOf(
        "WhatsApp" to "com.whatsapp",
        "WhatsApp Business" to "com.whatsapp.w4b",
        "YouTube" to "com.youtube",
        "YouTube Music" to "com.youtube.music",
        "Claude" to "com.claude",
        "Spotify" to "com.spotify",
        "Chrome" to "com.chrome",
        "Maps" to "com.maps",
        "Cámara" to "com.cam",
        "Calculadora" to "com.calc",
        "Duolingo" to "com.duolingo",
    )

    private fun pkg(name: String, list: List<Pair<String, String>> = apps) =
        (AppMatcher.resolve(name, list) as? AppMatch.Found)?.app?.second

    @Test fun aliasesReachTheInstalledLabel() {
        assertEquals("com.whatsapp", pkg("wasap"))
        assertEquals("com.youtube", pkg("yutub"))
        assertEquals("com.claude", pkg("clod"))
        assertEquals("com.spotify", pkg("espotifai"))
        assertEquals("com.chrome", pkg("google chrome"))
    }

    @Test fun smallTyposMatchWhenThereIsOneCandidate() {
        assertEquals("com.duolingo", pkg("duolinguo"))
        assertEquals("com.calc", pkg("calculadroa"))
        assertEquals("com.cam", pkg("camara"))
    }

    @Test fun shortNamesAreNeverGuessed() {
        assertTrue(AppMatcher.resolve("tik", apps) is AppMatch.None)
        assertTrue(AppMatcher.resolve("map", listOf("Mar" to "com.mar")) is AppMatch.None)
    }

    @Test fun wrongAppIsNotGuessed() {
        assertTrue(AppMatcher.resolve("tiktok", apps) is AppMatch.None)
        assertTrue(AppMatcher.resolve("netflix", apps) is AppMatch.None)
    }

    @Test fun twoCloseCandidatesAskInsteadOfGuessing() {
        val list = listOf("Fotos" to "com.fotos", "Foto" to "com.foto2", "Fotito" to "com.fotito")
        val result = AppMatcher.resolve("fotas", list)
        assertTrue(result.toString(), result is AppMatch.Ambiguous)
        assertTrue((result as AppMatch.Ambiguous).options.size >= 2)
        assertEquals(null, bestApp("fotas", list))
    }

    @Test fun exactMatchBeatsFuzzy() = assertEquals("com.youtube", pkg("youtube"))

    @Test fun distanceBasics() {
        assertEquals(0, AppMatcher.distance("abc", "abc"))
        assertEquals(1, AppMatcher.distance("abc", "abd"))
        assertEquals(1, AppMatcher.distance("abc", "abcd"))
        assertEquals(3, AppMatcher.distance("", "abc"))
    }

    @Test fun parserOutputFindsTheRightAppEndToEnd() {
        val spoken = listOf("abre wasap", "ábreme el yutub", "abre clod", "abre google chrome", "abre cámara")
        val expected = listOf("com.whatsapp", "com.youtube", "com.claude", "com.chrome", "com.cam")
        spoken.zip(expected).forEach { (phrase, want) ->
            val command = CommandParser.parse(phrase) as VoiceCommand.OpenApp
            assertEquals(phrase, want, pkg(command.name))
        }
    }
}
