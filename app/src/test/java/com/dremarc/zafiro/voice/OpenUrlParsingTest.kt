package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenUrlParsingTest {
    private fun parse(text: String) = CommandParser.parse(text)

    @Test fun es_claudeEnNavegadorDeBrave() =
        assertEquals(VoiceCommand.OpenUrl("Claude", "brave"), parse("abre Claude en el navegador de Brave"))
    @Test fun es_claudeEnBrave() = assertEquals(VoiceCommand.OpenUrl("Claude", "brave"), parse("Zafiro, abre Claude en Brave"))
    @Test fun es_conPuedes() = assertEquals(VoiceCommand.OpenUrl("Claude", "chrome"), parse("¿puedes abrir Claude en Chrome?"))
    @Test fun en_openIn() = assertEquals(VoiceCommand.OpenUrl("YouTube", "firefox"), parse("open YouTube in Firefox"))
    @Test fun en_openOnTheBrowser() = assertEquals(VoiceCommand.OpenUrl("GitHub", "brave"), parse("open GitHub on the Brave browser"))
    @Test fun fr_dans() = assertEquals(VoiceCommand.OpenUrl("Gmail", "brave"), parse("ouvre Gmail dans Brave"))
    @Test fun pt_no() = assertEquals(VoiceCommand.OpenUrl("Instagram", "chrome"), parse("abra o Instagram no Chrome"))
    @Test fun genericBrowser() = assertEquals(VoiceCommand.OpenUrl("Claude", null), parse("abre Claude en el navegador"))
    @Test fun pageFiller() = assertEquals(VoiceCommand.OpenUrl("Claude", "brave"), parse("abre la página de Claude en Brave"))
    @Test fun bareDomain() = assertEquals(VoiceCommand.OpenUrl("claude.ai"), parse("abre claude.ai"))
    @Test fun entraA() = assertEquals(VoiceCommand.OpenUrl("github.com"), parse("entra a github.com"))
    @Test fun veAConBrowser() = assertEquals(VoiceCommand.OpenUrl("youtube.com", "brave"), parse("ve a youtube.com en Brave"))
    @Test fun goTo() = assertEquals(VoiceCommand.OpenUrl("github.com"), parse("go to github.com"))
    @Test fun fullUrl() = assertEquals(VoiceCommand.OpenUrl("https://claude.ai/new"), parse("open https://claude.ai/new"))

    @Test fun plainAppStaysApp() {
        assertEquals(VoiceCommand.OpenApp("Spotify"), parse("abre Spotify"))
        assertEquals(VoiceCommand.OpenApp("Brave"), parse("abre Brave"))
        assertEquals(VoiceCommand.OpenApp("cámara"), parse("abre la app de cámara"))
    }

    @Test fun fileNameIsNotADomain() = assertEquals(VoiceCommand.OpenApp("notas.txt"), parse("abre notas.txt"))
    @Test fun navigateToPlaceStaysNavigate() = assertEquals(VoiceCommand.Navigate("la plaza mayor"), parse("ir a la plaza mayor"))
    @Test fun nonBrowserTailIsNotUrl() = assertEquals(VoiceCommand.OpenApp("youtube en spotify"), parse("abre youtube en spotify"))
    @Test fun latestVideoStillWins() = assertEquals(VoiceCommand.PlayVideo("Fazt"), parse("abre el último video de Fazt"))

    @Test fun requiresNoConfirmation() = assertEquals(false, VoiceCommand.OpenUrl("x").requiresConfirmation())

    @Test fun aiOpenUrlValid() =
        assertEquals(
            VoiceCommand.OpenUrl("Claude", "brave", "https://claude.ai"),
            AiActionParser.parse("""{"action":"open_url","args":{"site":"Claude","url":"https://claude.ai","browser":"brave"}}"""),
        )

    @Test fun aiOpenUrlDropsUnsafeUrl() =
        assertEquals(
            VoiceCommand.OpenUrl("Claude", null, null),
            AiActionParser.parse("""{"action":"open_url","args":{"site":"Claude","url":"javascript:alert(1)","browser":""}}"""),
        )

    @Test fun aiOpenUrlUsesHostWhenNoSite() =
        assertEquals(
            VoiceCommand.OpenUrl("example.com", null, "https://example.com/x"),
            AiActionParser.parse("""{"action":"open_url","args":{"url":"https://www.example.com/x"}}""".replace("www.", "")),
        )

    @Test fun aiOpenUrlNeedsSomething() =
        assertNull(AiActionParser.parse("""{"action":"open_url","args":{"site":"","url":"file:///x"}}"""))

    @Test fun promptMentionsOpenUrl() = assert("open_url" in AiActionParser.SYSTEM_PROMPT)
}
