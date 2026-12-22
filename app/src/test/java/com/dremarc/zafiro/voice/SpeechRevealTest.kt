package com.dremarc.zafiro.voice

import com.dremarc.zafiro.data.voice.SpeechText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechRevealTest {

    @Test
    fun spansCoverTheTextInOrder() {
        val spans = SpeechReveal.spans(10, 40, listOf("uno dos", "tres cuatro cinco seis"))
        assertEquals(10, spans.first().start)
        assertEquals(40, spans.last().end)
        assertEquals(spans[0].end, spans[1].start)
        assertTrue(spans[0].end in 15..20)
    }

    @Test
    fun revealStopsAtTheEndOfAWord() {
        val text = "Hola Ana, ¿cómo estás hoy?"
        val span = RevealSpan(0, text.length, text.length)
        assertEquals(4, SpeechReveal.at(span, 2, text))
        assertEquals(text.length, SpeechReveal.at(span, text.length, text))
        assertEquals(0, SpeechReveal.at(span, 0, text))
    }

    @Test
    fun visibleShowsEverythingWhenNotSpeaking() {
        assertEquals("Hola Ana", SpeechReveal.visible("Hola Ana", 0, speaking = false))
        assertEquals("Hola", SpeechReveal.visible("Hola Ana", 5, speaking = true))
        assertEquals("Hola Ana", SpeechReveal.visible("Hola Ana", Int.MAX_VALUE, speaking = true))
    }

    @Test
    fun leadSplitsOnlyTheFirstLongSentenceAtAComma() {
        val first = "Mañana en Lima habrá sol por la mañana, nubes por la tarde y una temperatura máxima de veinticuatro grados."
        val parts = SpeechText.lead(listOf(first, "Lleva paraguas."))
        assertEquals("Mañana en Lima habrá sol por la mañana,", parts[0])
        assertEquals(first.substringAfter(", "), parts[1])
        assertEquals("Lleva paraguas.", parts[2])
    }

    @Test
    fun leadUsesAConjunctionWhenThereIsNoComma() {
        val first = "Ya puse la alarma para las siete de la mañana y también te recuerdo la reunión de las nueve en punto."
        val parts = SpeechText.lead(listOf(first))
        assertEquals(2, parts.size)
        assertTrue(parts[1].startsWith("y "))
        assertTrue(parts[0].length <= SpeechText.LEAD_MAX)
    }

    @Test
    fun leadKeepsShortOrUnbreakableSentences() {
        assertEquals(listOf("Listo."), SpeechText.lead(listOf("Listo.")))
        val long = "Supercalifragilísticoespialidoso".repeat(4)
        assertEquals(listOf(long), SpeechText.lead(listOf(long)))
        assertEquals(emptyList<String>(), SpeechText.lead(emptyList()))
    }
}
