package com.dremarc.zafiro.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryCleanerTest {
    private fun parse(s: String) = CommandParser.parse(s)

    @Test fun stripsContainerNouns() {
        assertEquals("Milo J", QueryCleaner.clean("una canción de Milo J").query)
        assertEquals("Queen", QueryCleaner.clean("the song by Queen").query)
        assertEquals("La Oreja de Van Gogh", QueryCleaner.clean("La Oreja de Van Gogh").query)
    }

    @Test fun extractsApp() {
        val c = QueryCleaner.clean("Queen en Spotify")
        assertEquals("Queen", c.query)
        assertEquals("Spotify", c.app)
    }

    @Test fun plausibility() {
        assertFalse(QueryCleaner.isPlausible("busca algo"))
        assertFalse(QueryCleaner.isPlausible("uno dos tres cuatro cinco seis siete ocho nueve"))
        assertTrue(QueryCleaner.isPlausible("Milo J"))
    }

    @Test fun searchSong() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("busca una canción de Milo J"))
    @Test fun playTheme() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("pon la canción de Milo J"))
    @Test fun playTema() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("reproduce el tema de Milo J"))
    @Test fun searchMusic() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("busca música de Milo J"))
    @Test fun searchVideo() = assertEquals(VoiceCommand.PlayVideo("", "Milo J", false), parse("busca un video de Milo J"))
    @Test fun searchOnSpotify() = assertEquals(VoiceCommand.PlayMusic("Milo J", "spotify"), parse("busca Milo J en spotify"))
    @Test fun searchOnYoutube() = assertEquals(VoiceCommand.PlayVideo("", "Milo J", false), parse("busca Milo J en youtube"))
    @Test fun plainWebSearchUntouched() = assertEquals(VoiceCommand.WebSearch("recetas de pizza"), parse("busca recetas de pizza"))

    @Test fun aiSearchAction() {
        val args = Json.parseToJsonElement("""{"query":"busca una canción de Milo J","app":"spotify"}""").jsonObject
        assertEquals(VoiceCommand.PlayMusic("Milo J", "spotify"), AiActionParser.fromAction("search", args))
        val play = Json.parseToJsonElement("""{"query":"pon música de Milo J","app":""}""").jsonObject
        assertEquals(VoiceCommand.PlayMusic("Milo J", ""), AiActionParser.fromAction("play_music", play))
        assertTrue(AiActionParser.SYSTEM_PROMPT.contains("search {"))
    }
}
