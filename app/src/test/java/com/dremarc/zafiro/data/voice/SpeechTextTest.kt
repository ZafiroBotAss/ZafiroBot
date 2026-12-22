package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {
    @Test
    fun removesMarkdownLinksUrlsAndEmoji() {
        val text = "## Hola 👋\n**Mira** [esta guía](https://x.com/a) o https://example.com/b ✅"
        assertEquals("Hola. Mira esta guía o.", SpeechText.forSpeech(text))
    }

    @Test
    fun listsBecomeSentences() {
        assertEquals("Leche. Pan. Huevos.", SpeechText.forSpeech("- Leche\n- Pan\n- Huevos"))
        assertEquals("Paso uno. Paso dos.", SpeechText.forSpeech("1. Paso uno\n2. Paso dos"))
    }

    @Test
    fun expandsSpanishAbbreviationsAndUnits() {
        assertEquals(
            "Son aproximadamente 20 por ciento, 25 grados y 80 kilómetros por hora, por ejemplo.",
            SpeechText.forSpeech("Son aprox. 20 %, 25 °C y 80 km/h, p. ej."),
        )
        assertEquals("El doctor Pérez y la señora Ruiz.", SpeechText.forSpeech("El Dr. Pérez y la Sra. Ruiz."))
    }

    @Test
    fun expandsDatesTimesAndMoney() {
        assertEquals("Es el 22 de diciembre de 2026.", SpeechText.forSpeech("Es el 22/12/2026."))
        assertEquals("Cuesta 20 soles o 5 dólares.", SpeechText.forSpeech("Cuesta S/ 20 o $5."))
        assertEquals("A las 8:30 de la mañana y a las 9 de la noche.", SpeechText.forSpeech("A las 8:30 a. m. y a las 9 p.m."))
        assertEquals("A las 3 de la tarde.", SpeechText.forSpeech("A las 3 pm."))
    }

    @Test
    fun leavesOtherLanguagesAndPlainNumbersAlone() {
        assertEquals("Dr. Smith at 50%.", SpeechText.forSpeech("Dr. Smith at 50%.", "en"))
        assertEquals("Media taza: 1/2 y 3.5 litros.", SpeechText.forSpeech("Media taza: 1/2 y 3.5 litros."))
        assertEquals("Tengo 5 amigos y 2 a mi lado.", SpeechText.forSpeech("Tengo 5 amigos y 2 a mi lado."))
    }

    @Test
    fun chunksBySentenceAndKeepsDecimalsAndAbbreviations() {
        assertEquals(
            listOf("Hola.", "La raíz de 10 es 3.16, más o menos.", "¿Algo más?"),
            SpeechText.chunks("Hola. La raíz de 10 es 3.16, más o menos. ¿Algo más?"),
        )
        assertEquals(listOf("Habla el Sr. Pérez.", "Vale."), SpeechText.chunks("Habla el Sr. Pérez. Vale."))
    }

    @Test
    fun longSentencesSplitAtCommasWithinLimit() {
        val long = (1..30).joinToString(", ") { "elemento $it" } + "."
        val parts = SpeechText.chunks(long, max = 60)
        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.length <= 60 })
        assertEquals(long, parts.joinToString(" "))
    }

    @Test
    fun sentenceEndWaitsForMoreTextUnlessFinal() {
        assertEquals(-1, SpeechText.sentenceEnd("Hola", 0, final = false))
        assertEquals(-1, SpeechText.sentenceEnd("Hola.", 0, final = false))
        assertEquals(5, SpeechText.sentenceEnd("Hola.", 0, final = true))
        assertEquals(5, SpeechText.sentenceEnd("Hola. Qué", 0, final = false))
        assertEquals(-1, SpeechText.sentenceEnd("Vale 3.5", 0, final = false))
    }

    @Test
    fun pausesAddSpacesAndCollapseRepeats() {
        assertEquals("Hola, qué tal: bien; gracias.", SpeechText.pauses("Hola,qué tal:bien;gracias."))
        assertEquals("¿En serio? Sí.", SpeechText.pauses("¿En serio?Sí."))
        assertEquals("Fin. Luego sigue.", SpeechText.pauses("Fin.Luego sigue."))
        assertEquals("¡Qué bien! Vamos.", SpeechText.pauses("¡Qué bien!!! Vamos."))
        assertEquals("Bueno, pues...", SpeechText.pauses("Bueno ,pues......"))
        assertEquals("Hola, amigo", SpeechText.pauses("Hola , amigo"))
    }

    @Test
    fun pausesLeaveNumbersAndTimesAlone() {
        assertEquals("Pesa 3,5 kilos a las 10:30 y cuesta 3.5.", SpeechText.pauses("Pesa 3,5 kilos a las 10:30 y cuesta 3.5."))
        assertEquals("Mide 1.200,50 metros", SpeechText.pauses("Mide 1.200,50 metros"))
    }

    @Test
    fun forSpeechAppliesPauses() {
        assertEquals("Hola, mundo.", SpeechText.forSpeech("Hola,mundo"))
    }
}
