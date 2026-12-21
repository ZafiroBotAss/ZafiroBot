package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class VoiceSelectionTest {
    private fun voice(name: String, tag: String, quality: Int = 400, online: Boolean = false, installed: Boolean = true) =
        VoiceOption(name, Locale.forLanguageTag(tag), quality, online = online, installed = installed)

    private fun pick(
        voices: List<VoiceOption>,
        country: String = "",
        preferred: String = "",
        offlineOnly: Boolean = false,
        network: Boolean = true,
    ) = VoiceSelection.pick(voices, "es", country, preferred, offlineOnly, network)?.name

    @Test fun prefersHigherQuality() =
        assertEquals("b", pick(listOf(voice("a", "es-US", 300), voice("b", "es-US", 500))))

    @Test fun userCountryThenLatinAmericaBeforeSpain() {
        val voices = listOf(voice("es", "es-ES"), voice("mx", "es-MX"), voice("us", "es-US"))
        assertEquals("us", pick(voices))
        assertEquals("mx", pick(voices, country = "MX"))
        assertEquals("es", pick(voices, country = "ES"))
        assertEquals("mx", pick(voices.filter { it.name != "us" }, country = "DE"))
    }

    @Test fun poorLocalVoiceDoesNotBeatGoodForeignOne() =
        assertEquals("es", pick(listOf(voice("mx", "es-MX", 200), voice("es", "es-ES", 400)), country = "MX"))

    @Test fun skipsNotInstalledAndOtherLanguages() {
        assertEquals("ok", pick(listOf(voice("no", "es-US", 500, installed = false), voice("en", "en-US", 500), voice("ok", "es-ES"))))
        assertNull(pick(listOf(voice("en", "en-US"))))
        assertNull(pick(emptyList()))
    }

    @Test fun tieStaysOnDeviceButBetterOnlineWins() {
        assertEquals("local", pick(listOf(voice("cloud", "es-US", online = true), voice("local", "es-US"))))
        assertEquals("cloud", pick(listOf(voice("cloud", "es-US", 500, online = true), voice("local", "es-US"))))
    }

    @Test fun offlineOnlyOrNoNetworkDropsOnlineVoices() {
        val voices = listOf(voice("cloud", "es-US", 500, online = true), voice("local", "es-ES"))
        assertEquals("local", pick(voices, offlineOnly = true))
        assertEquals("local", pick(voices, preferred = "cloud", network = false))
        assertNull(pick(voices.take(1), offlineOnly = true))
    }

    @Test fun keepsChosenVoiceWhileUsable() {
        val voices = listOf(voice("best", "es-US", 500), voice("mine", "es-ES"))
        assertEquals("mine", pick(voices, preferred = "mine"))
        assertEquals("best", pick(voices, preferred = "gone"))
    }

    @Test fun understandsThreeLetterCodes() {
        val iso3 = VoiceOption("iso", Locale("spa", "USA"), 400)
        assertEquals("iso", pick(listOf(voice("es", "es-ES"), iso3), country = "US"))
    }

    @Test fun rateStaysInRange() {
        assertEquals(VoiceSelection.MAX_RATE, VoiceSelection.clampRate(9f), 0f)
        assertEquals(VoiceSelection.MIN_RATE, VoiceSelection.clampRate(0f), 0f)
        assertEquals(VoiceSelection.DEFAULT_RATE, VoiceSelection.clampRate(Float.NaN), 0f)
    }
}
