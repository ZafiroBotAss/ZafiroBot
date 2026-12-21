package com.dremarc.zafiro.voice

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionParserTest {
    @Test fun parsesCleanJson() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.SMS, "Ana", "hola"),
            AiActionParser.parse("""{"action":"send_message","args":{"channel":"sms","contact":"Ana","text":"hola"}}"""),
        )

    @Test fun toleratesFencesAndChatter() =
        assertEquals(
            VoiceCommand.SetAlarm(7, 15, "gym"),
            AiActionParser.parse("Claro:\n```json\n{\"action\": \"set_alarm\", \"args\": {\"hour\": 7, \"minute\": 15, \"label\": \"gym\"}}\n```"),
        )

    @Test fun bracesInsideStringsDoNotBreakExtraction() =
        assertEquals(
            VoiceCommand.Reply("usa } y { con cuidado"),
            AiActionParser.parse("""{"action":"reply","args":{"text":"usa } y { con cuidado"}}"""),
        )

    @Test fun rejectsInvalidValues() {
        assertNull(AiActionParser.parse("""{"action":"set_alarm","args":{"hour":25,"minute":0}}"""))
        assertNull(AiActionParser.parse("""{"action":"set_timer","args":{"seconds":0}}"""))
        assertNull(AiActionParser.parse("""{"action":"call","args":{}}"""))
        assertNull(AiActionParser.parse("""{"action":"format_disk","args":{}}"""))
        assertNull(AiActionParser.parse("""{"action":"none","args":{}}"""))
        assertNull(AiActionParser.parse("no json here"))
        assertNull(AiActionParser.parse("""{"action": "call", "args": {"contact": """))
    }

    @Test fun aiCallsStillRequireConfirmation() {
        val call = AiActionParser.parse("""{"action":"call","args":{"contact":"Ana"}}""")!!
        assertTrue(call.requiresConfirmation())
        assertFalse(AiActionParser.parse("""{"action":"web_search","args":{"query":"x"}}""")!!.requiresConfirmation())
    }

    @Test fun plannerPrefersFreeProviderWithKey() {
        val settings = AppSettings(
            webSearchEnabled = true,
            googleEnabled = true,
            freeAi = mapOf(FreeProvider.GEMINI to FreeProviderSettings(apiKeys = listOf("k"))),
        )
        val planned = AiActionParser.plannerSettings(settings)
        assertEquals(AppSettings.ENGINE_AUTO, planned.engine)
        assertTrue(planned.freeAiEnabled)
        assertFalse(planned.webSearchEnabled)
        assertFalse(planned.googleEnabled)
        assertEquals(AiActionParser.SYSTEM_PROMPT, planned.systemPrompt)
    }

    @Test fun plannerLetsFreeProvidersFallBack() {
        val chosen = AppSettings(
            engine = FreeProvider.GROQ.name,
            freeAi = mapOf(
                FreeProvider.GROQ to FreeProviderSettings(apiKeys = listOf("a")),
                FreeProvider.GEMINI to FreeProviderSettings(apiKeys = listOf("b")),
            ),
        )
        assertEquals(AppSettings.ENGINE_AUTO, AiActionParser.plannerSettings(chosen).engine)
        assertEquals(AppSettings.ENGINE_AUTO, AiActionParser.plannerSettings(AppSettings()).engine)
    }
}

class LinkBuilderTest {
    @Test fun whatsAppLinks() {
        assertEquals("https://wa.me/34612345678?text=hola%20Ana", LinkBuilder.whatsApp("+34 612 345 678", "hola Ana"))
        assertEquals("https://wa.me/34612345678", LinkBuilder.whatsApp("0034612345678", ""))
        assertEquals("https://wa.me/?text=hi", LinkBuilder.whatsApp(null, "hi"))
    }

    @Test fun bestAppMatching() {
        val apps = listOf("Spotify" to "com.spotify", "Google Maps" to "com.maps", "Cámara" to "com.cam")
        assertEquals("com.spotify", bestApp("spotify", apps)?.second)
        assertEquals("com.maps", bestApp("maps", apps)?.second)
        assertEquals("com.cam", bestApp("camara", apps)?.second)
        assertNull(bestApp("tiktok", apps))
    }

    @Test fun contactPicking() {
        val rows = listOf(ResolvedContact("Ana María", "1"), ResolvedContact("Ana", "2"), ResolvedContact("Mariana", "3"))
        assertEquals("2", ContactResolver.pick(rows, "ana")?.number)
        assertEquals("1", ContactResolver.pick(listOf(rows[0]), "ana maria")?.number)
        assertEquals("3", ContactResolver.pick(rows, "mariana")?.number)
        assertNull(ContactResolver.pick(rows, "pedro"))
    }

    @Test fun parsesYoutubeLatest() =
        assertEquals(
            VoiceCommand.PlayVideo("MrBeast", "", true),
            AiActionParser.parse("""{"action":"youtube_video","args":{"channel":"MrBeast","which":"latest"}}"""),
        )

    @Test fun parsesYoutubeSearch() =
        assertEquals(
            VoiceCommand.PlayVideo("MrBeast", "la isla", false),
            AiActionParser.parse("""{"action":"youtube_video","args":{"channel":"MrBeast","query":"la isla","which":"search"}}"""),
        )

    @Test fun youtubeLatestWithoutChannelIsRejected() =
        assertNull(AiActionParser.parse("""{"action":"youtube_video","args":{"which":"latest"}}"""))

    @Test fun plannerProblemWhenNothingConfigured() = assertTrue(AiActionParser.plannerProblem(AppSettings()) != null)

    @Test fun plannerProblemClearedWithNvidiaKey() {
        val s = AppSettings(freeAi = mapOf(FreeProvider.NVIDIA to FreeProviderSettings(apiKeys = listOf("k"))))
        assertNull(AiActionParser.plannerProblem(s))
        assertEquals(AppSettings.ENGINE_AUTO, AiActionParser.plannerSettings(s).engine)
    }
}
