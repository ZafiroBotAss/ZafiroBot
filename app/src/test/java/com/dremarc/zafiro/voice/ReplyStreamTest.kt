package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyStreamTest {
    private fun feedAll(stream: ReplyStream, vararg parts: String): List<String> =
        parts.flatMap { stream.feed(it) }

    @Test
    fun replyActionIsSpokenSentenceBySentenceAsItArrives() {
        val s = ReplyStream()
        assertEquals(emptyList<String>(), s.feed("{\"action\": \"re"))
        assertEquals(ReplyStream.Mode.UNDECIDED, s.mode)
        assertEquals(emptyList<String>(), s.feed("ply\", \"args\": {\"text\": \"Hola, soy"))
        assertEquals(ReplyStream.Mode.REPLY, s.mode)
        assertEquals("Hola, soy", s.shown)
        assertEquals(listOf("Hola, soy Zafiro."), s.feed(" Zafiro. ¿Qué"))
        assertEquals(listOf("¿Qué tal?"), s.feed(" tal?\"}}"))
        assertEquals(emptyList<String>(), s.finish())
        assertTrue(s.spoke)
        assertEquals("Hola, soy Zafiro. ¿Qué tal?", s.spokenText.toString())
    }

    @Test
    fun decodesEscapesSplitAcrossChunks() {
        val s = ReplyStream()
        val out = feedAll(s, "{\"action\":\"reply\",\"args\":{\"text\":\"Dijo \\", "\"sí\\\". Vale \\u00", "e1rbol.\"}}")
        assertEquals(listOf("Dijo \"sí\".", "Vale árbol."), out)
    }

    @Test
    fun actionsAndPlansWaitForTheWholeAnswer() {
        for (raw in listOf(
            "{\"action\":\"open_app\",\"args\":{\"app\":\"Spotify\"}}",
            "{\"actions\":[{\"action\":\"reply\",\"args\":{\"text\":\"Hola. Abro.\"}}]}",
            "```json\n{\"action\":\"reply\"}```",
            "{\"args\":{\"text\":\"Hola. Adiós.\"},\"action\":\"reply\"}",
        )) {
            val s = ReplyStream()
            assertEquals(raw, emptyList<String>(), feedAll(s, *raw.chunked(7).toTypedArray()))
            assertEquals(raw, emptyList<String>(), s.finish())
            assertEquals(raw, ReplyStream.Mode.WAIT, s.mode)
            assertFalse(s.spoke)
            assertEquals("", s.shown)
        }
    }

    @Test
    fun plainProseIsSpokenAndRouterMarkIsDropped() {
        val s = ReplyStream()
        val out = feedAll(s, "  Claro. La capital", " es Lima.\n\n_vía Groq_")
        assertEquals(ReplyStream.Mode.PROSE, s.mode)
        assertEquals(listOf("Claro.", "La capital es Lima."), out + s.finish())
    }

    @Test
    fun proseThatTurnsIntoJsonStopsSpeaking() {
        val s = ReplyStream()
        assertEquals(emptyList<String>(), s.feed("Vale. "))
        assertEquals(emptyList<String>(), s.feed("{\"action\":\"open_app\"}. Más."))
        assertEquals(ReplyStream.Mode.WAIT, s.mode)
        assertEquals(emptyList<String>(), s.finish())
        assertFalse(s.spoke)
        assertEquals("", s.shown)
    }

    @Test
    fun proseFollowedByAnActionIsNeverSpokenNorShown() {
        val s = ReplyStream()
        val out = feedAll(s, "Listo. Te lo abro ", "ahora mismo. ", "{\"action\":\"open_app\",\"args\":{\"app\":\"Spotify\"}}")
        assertEquals(emptyList<String>(), out + s.finish())
        assertEquals(ReplyStream.Mode.WAIT, s.mode)
        assertFalse(s.spoke)
        assertEquals("", s.shown)
    }

    @Test
    fun longProseStartsSpeakingBeforeTheEnd() {
        val s = ReplyStream()
        val sentence = "Lima es la capital del Perú y está junto al mar. "
        val out = feedAll(s, *Array(6) { sentence })
        assertTrue(out.isNotEmpty())
        assertTrue(s.spoke)
        assertTrue(s.shown.startsWith("Lima"))
    }

    @Test
    fun shortProseWaitsAndComesWholeOnFinish() {
        val s = ReplyStream()
        assertEquals(emptyList<String>(), s.feed("Claro. Son las tres."))
        assertEquals("", s.shown)
        assertEquals(listOf("Claro.", "Son las tres."), s.finish())
    }

    @Test
    fun lastSentenceWithoutPunctuationComesOnFinish() {
        val s = ReplyStream()
        assertEquals(emptyList<String>(), s.feed("{\"action\":\"reply\",\"args\":{\"text\":\"Son las tres"))
        assertEquals(listOf("Son las tres"), s.feed("\"}}"))
    }

    @Test
    fun stopsAtTheSpokenLengthCap() {
        val s = ReplyStream()
        val sentence = "Esta es una frase bastante larga para probar el tope. "
        val out = s.feed(sentence.repeat(30)) + s.finish()
        assertTrue(out.isNotEmpty())
        assertTrue(out.joinToString(" ").length <= AiActionParser.MAX_REPLY_CHARS)
    }

    @Test
    fun firstSentenceIsSpokenBeforeTwoHundredChars() {
        val s = ReplyStream()
        assertEquals(emptyList<String>(), s.feed("Lima es la capital del Perú. "))
        val out = s.feed("Está junto al océano Pacífico y tiene casi diez millones de habitantes.")
        assertEquals(listOf("Lima es la capital del Perú."), out)
        assertTrue(s.spoke)
    }

    @Test
    fun jsonAfterEarlyReleaseIsNeverSpokenNorShown() {
        val s = ReplyStream()
        val spoken = ArrayList<String>()
        val parts = listOf(
            "Lima es la capital del Perú. ",
            "Está junto al océano Pacífico y tiene mucha gente. ",
            "{\"action\":\"open_app\",",
            "\"args\":{\"app\":\"Spotify\"}}",
        )
        for (part in parts) {
            spoken += s.feed(part)
            assertFalse(s.shown.contains('{'))
        }
        spoken += s.finish()
        assertEquals(ReplyStream.Mode.WAIT, s.mode)
        assertTrue(spoken.none { it.contains('{') || it.contains("action") })
        assertTrue(s.spokenText.none { it == '{' })
    }

    @Test
    fun jsonGluedToTheLastSentenceIsNotSpoken() {
        val s = ReplyStream()
        val spoken = ArrayList<String>()
        spoken += s.feed("Hola. Todo bien por aquí, gracias por preguntar, y tú qué tal. {\"action\":\"call\",")
        spoken += s.feed("\"args\":{\"contact\":\"Ana\"}}")
        spoken += s.finish()
        assertTrue(spoken.none { it.contains('{') || it.contains("call") })
        assertEquals(ReplyStream.Mode.WAIT, s.mode)
    }

    @Test
    fun fenceAfterEarlyReleaseIsNeverSpoken() {
        val s = ReplyStream()
        val spoken = ArrayList<String>()
        spoken += s.feed("Aquí tienes el resultado de la operación. Es muy sencillo de entender, mira. ")
        spoken += s.feed("```json\n{\"action\":\"reply\"}\n```")
        spoken += s.finish()
        assertTrue(spoken.none { it.contains('`') || it.contains('{') })
    }

    @Test
    fun actionAfterSpokenProseStaysUnexecutable() {
        val s = ReplyStream()
        s.feed("Lima es la capital del Perú. Está junto al océano Pacífico y tiene mucha gente. ")
        s.feed("{\"action\":\"send_message\",\"args\":{\"contact\":\"Ana\",\"text\":\"hola\"}}")
        s.finish()
        assertTrue(s.spoke)
        assertTrue(s.spokenText.toString().none { it == '{' || it == '}' })
        assertEquals(ReplyStream.Mode.WAIT, s.mode)
    }
}
