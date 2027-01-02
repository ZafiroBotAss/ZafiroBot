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

    // ---- «abre Claude» oído como «Club» y otras malas lecturas, con listas de apps instaladas realistas ----

    private val phone = listOf(
        "Chrome" to "com.android.chrome",
        "ChatGPT" to "com.openai.chatgpt",
        "Claude" to "com.anthropic.claude",
        "Echo Music" to "iad1tya.echo.music",
        "Gmail" to "com.google.android.gm",
        "Instagram" to "com.instagram.android",
        "Maps" to "com.google.android.apps.maps",
        "Spotify" to "com.spotify.music",
        "TikTok" to "com.zhiliaoapp.musically",
        "WhatsApp" to "com.whatsapp",
        "YouTube" to "com.google.android.youtube",
    )
    private val penguin = "Club Penguin" to "com.disney.clubpenguin"

    @Test fun mishearingsReachTheInstalledApp() {
        val table = mapOf(
            "club" to "com.anthropic.claude", "clo" to "com.anthropic.claude", "clod" to "com.anthropic.claude",
            "claud" to "com.anthropic.claude", "klod" to "com.anthropic.claude", "Claude" to "com.anthropic.claude",
            "guasap" to "com.whatsapp", "wasap" to "com.whatsapp", "whatsap" to "com.whatsapp", "wats app" to "com.whatsapp",
            "yutub" to "com.google.android.youtube", "iutub" to "com.google.android.youtube", "you tube" to "com.google.android.youtube",
            "tiktok" to "com.zhiliaoapp.musically", "tic toc" to "com.zhiliaoapp.musically", "tik tok" to "com.zhiliaoapp.musically",
            "chat gpt" to "com.openai.chatgpt", "chat yipiti" to "com.openai.chatgpt",
            "echo" to "iad1tya.echo.music", "eco music" to "iad1tya.echo.music",
            "espotifai" to "com.spotify.music", "jimail" to "com.google.android.gm", "mapas" to "com.google.android.apps.maps",
        )
        table.forEach { (heard, want) -> assertEquals(heard, want, pkg(heard, phone)) }
    }

    @Test fun clubNeverSilentlyBecomesAnUnrelatedApp() {
        // Claude y Club Penguin instaladas: «club» puede ser cualquiera de las dos -> se pregunta.
        val both = AppMatcher.resolve("club", phone + penguin)
        assertTrue(both.toString(), both is AppMatch.Ambiguous)
        assertEquals(setOf("Claude", "Club Penguin"), (both as AppMatch.Ambiguous).options.map { it.first }.toSet())
        // Solo Club Penguin (sin Claude): tampoco se abre sola; se pregunta «¿Quisiste decir Club Penguin?».
        val only = AppMatcher.resolve("club", phone.filter { it.first != "Claude" } + penguin)
        assertEquals(AppMatch.Ambiguous(listOf(penguin)), only)
        // Sin Claude ni nada parecido: no hay app.
        assertEquals(AppMatch.None, AppMatcher.resolve("club", phone.filter { it.first != "Claude" }))
        // Una app que se llama exactamente «Club» sí es lo que se pidió.
        assertEquals("com.club", pkg("club", phone.filter { it.first != "Claude" } + ("Club" to "com.club")))
    }

    @Test fun strongAliasIsNeverFuzzedIntoSomethingElse() {
        val noClaude = phone.filter { it.first != "Claude" } + penguin + ("Clock" to "com.clock") + ("Cloud Drive" to "com.cloud")
        assertEquals(AppMatch.None, AppMatcher.resolve("clod", noClaude))
        assertEquals(AppMatch.None, AppMatcher.resolve("claude", noClaude))
        assertEquals(AppMatch.None, AppMatcher.resolve("netflix", phone))
        assertEquals(AppMatch.None, AppMatcher.resolve("echo music", listOf("Music" to "com.samsung.music")))
    }

    @Test fun echoShortLabelStillMatches() =
        assertEquals("com.echo", pkg("eco music", listOf("Echo" to "com.echo", "Calculadora" to "com.calc")))

    @Test fun aliasHelpers() {
        assertEquals("Claude", AppAliases.likely("Club"))
        assertEquals(null, AppAliases.canonical("club"))
        assertTrue(AppAliases.isWeak("club"))
        assertTrue(!AppAliases.isKnown("club"))
        assertEquals("Claude", AppAliases.canonical("clod"))
    }

    @Test fun parserKeepsTheWeakWordSoTheMatcherCanAsk() {
        val command = CommandParser.parse("abre club") as VoiceCommand.OpenApp
        assertEquals("club", command.name)
        assertTrue(AppMatcher.resolve(command.name, phone + penguin) is AppMatch.Ambiguous)
    }
}
