package com.dremarc.zafiro.voice

import com.dremarc.zafiro.voice.NameResolver.Candidate
import com.dremarc.zafiro.voice.NameResolver.Resolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameResolverTest {
    private fun cands(vararg names: String) = names.map { Candidate(it) }

    private val artists = cands(
        "Milo J", "Karol G", "Duki", "Grupo 5", "Bryan Adams", "Bad Bunny", "J Balvin", "Peso Pluma", "Feid",
    )

    private fun sure(name: String) = Resolution.Sure(name)

    // ---- soundKey ----

    @Test fun keyMergesBandV() = assertEquals(NameResolver.soundKey("baca"), NameResolver.soundKey("Vaca"))

    @Test fun keyMergesCeCiSZ() {
        assertEquals(NameResolver.soundKey("sesar"), NameResolver.soundKey("Cesar"))
        assertEquals(NameResolver.soundKey("seta"), NameResolver.soundKey("zeta"))
    }

    @Test fun keyMergesLlAndY() = assertEquals(NameResolver.soundKey("caye"), NameResolver.soundKey("Calle"))

    @Test fun keyMergesQuKC() {
        assertEquals("kike", NameResolver.soundKey("Quique"))
        assertEquals(NameResolver.soundKey("kasa"), NameResolver.soundKey("casa"))
    }

    @Test fun keyHIsSilent() = assertEquals(NameResolver.soundKey("ola"), NameResolver.soundKey("Hola"))

    @Test fun keyGeGiIsJ() {
        assertEquals(NameResolver.soundKey("jente"), NameResolver.soundKey("Gente"))
        // gue/gui keep the hard g, so "guerra" is NOT "jerra".
        assertNotEquals(NameResolver.soundKey("jera"), NameResolver.soundKey("Guerra"))
        assertEquals("gera", NameResolver.soundKey("Guerra"))
    }

    @Test fun keyDoubleLettersCollapse() = assertEquals(NameResolver.soundKey("caro"), NameResolver.soundKey("Carro"))

    @Test fun keyPhIsF() = assertEquals(NameResolver.soundKey("fil"), NameResolver.soundKey("Phil"))

    @Test fun keyChStaysDistinct() {
        assertNotEquals(NameResolver.soundKey("siko"), NameResolver.soundKey("chico"))
    }

    @Test fun keyFoldsAccentsPunctuationAndCase() {
        assertEquals(NameResolver.soundKey("paris"), NameResolver.soundKey("PARÍS"))
        assertEquals(NameResolver.soundKey("obrien"), NameResolver.soundKey("O'Brien"))
        assertEquals("milojota", NameResolver.soundKey("MILO, J."))
        assertEquals(NameResolver.soundKey("mi-lo"), NameResolver.soundKey("milo"))
    }

    @Test fun keySingleLettersAreSpoken() {
        assertEquals("jota", NameResolver.soundKey("j"))
        assertEquals(NameResolver.soundKey("je"), NameResolver.soundKey("g"))
        assertEquals("ka", NameResolver.soundKey("k"))
        assertEquals("ubedoble", NameResolver.soundKey("w"))
        assertEquals(NameResolver.soundKey("milo jota"), NameResolver.soundKey("Milo J"))
        assertEquals(NameResolver.soundKey("karol ge"), NameResolver.soundKey("Karol G"))
    }

    @Test fun keyDigitsAreSpoken() {
        assertEquals(NameResolver.soundKey("grupo cinco"), NameResolver.soundKey("Grupo 5"))
        assertEquals(NameResolver.soundKey("grupo5"), NameResolver.soundKey("grupo cinco"))
        assertEquals(NameResolver.soundKey("tres"), NameResolver.soundKey("3"))
        assertEquals(NameResolver.soundKey("veinte"), NameResolver.soundKey("20"))
        assertEquals(NameResolver.soundKey("noventa"), NameResolver.soundKey("90"))
    }

    @Test fun keyRoundNumbersReadAsSpanishNumbers() {
        assertEquals(NameResolver.soundKey("mil"), NameResolver.soundKey("1000"))
        assertEquals(NameResolver.soundKey("cien"), NameResolver.soundKey("100"))
        assertEquals(NameResolver.soundKey("dos mil"), NameResolver.soundKey("2000"))
        assertEquals(NameResolver.soundKey("ciento cincuenta"), NameResolver.soundKey("150"))
        assertEquals(NameResolver.soundKey("quinientos"), NameResolver.soundKey("500"))
        assertEquals(NameResolver.soundKey("dos mil veinticuatro"), NameResolver.soundKey("2024"))
        assertEquals(NameResolver.soundKey("mil jota"), NameResolver.soundKey("1000J"))
        assertEquals(NameResolver.soundKey("mil jota"), NameResolver.soundKey("1000 J"))
    }

    @Test fun keyLongOrZeroPaddedNumbersStayDigitByDigit() {
        assertEquals(NameResolver.soundKey("cero cero siete"), NameResolver.soundKey("007"))
        assertEquals(NameResolver.soundKey("uno dos tres cuatro cinco"), NameResolver.soundKey("12345"))
    }

    @Test fun mil_jota_isMiloJ() {
        // «1000J» / «mil j» (recognizer) vs «Milo J»: "miljota" vs "milojota" = 1 edit / 8 = 0.125 <= 0.20.
        assertEquals(sure("Milo J"), NameResolver.resolve("1000J", artists))
        assertEquals(sure("Milo J"), NameResolver.resolve("1000 J", artists))
        assertEquals(sure("Milo J"), NameResolver.resolve("mil j", artists))
        assertEquals(sure("Milo J"), NameResolver.resolve("mil jota", artists))
    }

    @Test fun numbersDoNotTurnUnrelatedNamesIntoMiloJ() {
        // «dos mil j» y «cien j» quedan lejos de «Milo J»: como mucho se pregunta, nunca se cambia sola.
        assertTrue(NameResolver.resolve("2000J", artists) !is Resolution.Sure)
        assertTrue(NameResolver.resolve("100 J", artists) !is Resolution.Sure)
    }

    @Test fun keyJhAndFinalYAreSpanishSounds() =
        assertEquals(NameResolver.soundKey("yoselin"), NameResolver.soundKey("Jhoselyn"))

    @Test fun keyXIsKs() = assertEquals(NameResolver.soundKey("termucs"), NameResolver.soundKey("Termux"))

    @Test fun keyOfGarbageIsEmpty() = assertEquals("", NameResolver.soundKey("  ...  "))

    // ---- resolve: must fix ----

    @Test fun miloJota() = assertEquals(sure("Milo J"), NameResolver.resolve("milo jota", artists))

    @Test fun karolGe() = assertEquals(sure("Karol G"), NameResolver.resolve("karol ge", artists))

    @Test fun duqui() = assertEquals(sure("Duki"), NameResolver.resolve("duqui", artists))

    @Test fun grupoCinco() = assertEquals(sure("Grupo 5"), NameResolver.resolve("grupo cinco", artists))

    @Test fun jotaBalvin() = assertEquals(sure("J Balvin"), NameResolver.resolve("jota balvin", artists))

    @Test fun yoselinBecomesJhoselyn() =
        assertEquals(sure("Jhoselyn"), NameResolver.resolve("yoselin", cands("Jhoselyn", "Karol G", "Milo J")))

    @Test fun brayanBecomesBryan() =
        // key "brayan" vs "bryan": 1 edit / 6 = 0.167 <= 0.20
        assertEquals(sure("Bryan"), NameResolver.resolve("brayan", cands("Bryan", "Brenda", "Duki")))

    @Test fun termucsBecomesTermux() =
        assertEquals(
            sure("Termux"),
            NameResolver.resolve("termucs", cands("Termux", "Chrome", "Spotify", "WhatsApp", "Telegram", "Calculadora", "Maps")),
        )

    @Test fun aliasIsMatchedAndReturnsTheName() {
        val c = listOf(Candidate("Mensajes", listOf("whatsapp")), Candidate("Chrome"))
        assertEquals(sure("Mensajes"), NameResolver.resolve("WhatsApp", c))
        // "whatsap" is not the alias spelling but sounds the same (silent h, pp collapses)
        assertEquals(sure("Mensajes"), NameResolver.resolve("whatsap", c))
    }

    // ---- resolve: must stay ----

    @Test fun sentenceWithJotaIsNotRewritten() =
        assertEquals(Resolution.None, NameResolver.resolve("la jota aragonesa", artists))

    @Test fun miloConLecheIsNotMiloJ() =
        assertEquals(Resolution.None, NameResolver.resolve("milo con leche", artists))

    @Test fun exactNameIsSure() = assertEquals(sure("Bryan Adams"), NameResolver.resolve("bryan adams", artists))

    @Test fun extraWordAgainstShortNameIsNone() {
        assertEquals(Resolution.None, NameResolver.resolve("bryan adams", cands("Bryan")))
        // the reverse (slot shorter than the candidate) is not fuzzy either
        assertEquals(Resolution.None, NameResolver.resolve("brayan", cands("Bryan Adams", "Duki")))
    }

    @Test fun sentencesOfMoreThanFiveWordsAreNone() =
        assertEquals(Resolution.None, NameResolver.resolve("dile a jessica que compre milo", artists))

    @Test fun emptyAndBlankAreNone() {
        assertEquals(Resolution.None, NameResolver.resolve("", artists))
        assertEquals(Resolution.None, NameResolver.resolve("   ", artists))
        assertEquals(Resolution.None, NameResolver.resolve("milo jota", emptyList()))
    }

    @Test fun slotMuchLongerThanAnyCandidateIsNone() =
        assertEquals(Resolution.None, NameResolver.resolve("duquisimoduquisimoduquisimo", cands("Duki")))

    @Test fun shortSlotsMustBeExact() {
        assertEquals(Resolution.None, NameResolver.resolve("ana", cands("Ane", "Eva")))
        assertEquals(sure("Ana"), NameResolver.resolve("ana", cands("Ana", "Eva")))
        // same sound (b/v) counts as exact
        assertEquals(sure("Eva"), NameResolver.resolve("eba", cands("Eva", "Ana")))
    }

    // ---- people ----

    private val people = cands("Ana Lopez", "Ana Lopes", "Luis Perez", "Maria Demo")

    @Test fun exactPersonWinsOverSoundAlike() =
        assertEquals(sure("Ana Lopes"), NameResolver.resolve("ana lopes", people, byFirstName = true))

    @Test fun soundAlikePeopleTieIsDoubt() {
        val r = NameResolver.resolve("ana lopez de", people, byFirstName = true)
        assertTrue(r.toString(), r is Resolution.Doubt)
        assertEquals(setOf("Ana Lopez", "Ana Lopes"), (r as Resolution.Doubt).names.toSet())
    }

    @Test fun sameFirstNameIsDoubtNeverSure() {
        val r = NameResolver.resolve("ana", people, byFirstName = true)
        assertEquals(Resolution.Doubt(listOf("Ana Lopez", "Ana Lopes")), r)
    }

    @Test fun uniqueFirstNameIsSure() =
        assertEquals(sure("Luis Perez"), NameResolver.resolve("luis", people, byFirstName = true))

    /**
     * "luisa" vs "Luis" is 1 edit / 5 = 0.20, which would pass the Sure threshold. But a trailing
     * a/o is a gender change, i.e. a different person, so in byFirstName mode such pairs are
     * never compared. Luisa is absent here, so the result is None (the heard text is kept).
     */
    @Test fun luisaNeverSilentlyBecomesLuis() {
        assertEquals(Resolution.None, NameResolver.resolve("luisa", people, byFirstName = true))
        assertEquals(sure("Luisa Demo"), NameResolver.resolve("luisa", cands("Luis Perez", "Luisa Demo"), byFirstName = true))
    }

    @Test fun mariaIsNotMario() =
        assertEquals(Resolution.None, NameResolver.resolve("mario", people, byFirstName = true))

    @Test fun doubtIsCappedAtFiveAndOrdered() {
        val many = listOf("Uno", "Dos", "Tres", "Cuatro", "Cinco", "Seis", "Siete", "Ocho").map { Candidate("Ana $it") }
        val r = NameResolver.resolve("ana", many, byFirstName = true)
        assertEquals(Resolution.Doubt(many.take(5).map { it.name }), r)
    }

    // ---- performance / scale ----

    private val filler = listOf(
        "Lunaria", "Vientos Del Sur", "Cobre Rojo", "Mar Adentro", "Tigre Azul", "Sol Naciente", "Puente Largo",
        "Noche Clara", "Fuego Lento", "Rio Seco", "Cometa Verde", "Nube Gris", "Piedra Vieja", "Campo Abierto",
        "Estrella Fugaz", "Dulce Veneno", "Hierro Frio", "Ola Grande", "Brisa Fina", "Sombra Corta", "Trueno Bajo",
        "Arena Roja", "Cielo Partido", "Lobo Manso", "Aguila Negra", "Isla Mansa", "Tierra Firme", "Luz Tenue",
        "Cuervo Blanco", "Viento Norte", "Rosa Salvaje", "Barro Dulce", "Camino Real", "Laguna Oscura", "Monte Alto",
        "Espejo Roto", "Tinta Fresca", "Volcan Dormido", "Perla Negra", "Humo Azul", "Caracol Veloz", "Roble Viejo",
        "Pluma Suave", "Cascada Fria", "Bosque Hondo", "Mirlo Pardo", "Alba Lejana", "Trigo Dorado", "Faro Perdido",
    )

    @Test fun sixtyCandidatesManyCalls() {
        val list = cands("Milo J", "Karol G", "Duki", "Grupo 5", "Bryan", "Jhoselyn", "Termux", "Ana Lopez", "Bad Bunny", "Feid") +
            filler.map { Candidate(it) }
        assertEquals(59, list.size)
        var hits = 0
        repeat(200) {
            if (NameResolver.resolve("milo jota", list) == sure("Milo J")) hits++
            if (NameResolver.resolve("rosa salvage", list) == sure("Rosa Salvaje")) hits++
            if (NameResolver.resolve("la jota aragonesa", list) == Resolution.None) hits++
        }
        assertEquals(600, hits)
        assertEquals(sure("Bryan"), NameResolver.resolve("brayan", list))
        assertEquals(sure("Termux"), NameResolver.resolve("termucs", list))
        assertEquals(sure("Jhoselyn"), NameResolver.resolve("yoselin", list))
    }
}
