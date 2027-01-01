package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptTest {

    @Test
    fun removesFillersAndRepeatedWords() {
        assertEquals("abre YouTube", TranscriptCleaner.clean("eh abre abre YouTube"))
        assertEquals("pon música", TranscriptCleaner.clean("mmm pon ehh música"))
        assertEquals("código dos dos", TranscriptCleaner.clean("código dos dos"))
        assertTrue(TranscriptCleaner.isFiller("Mmm"))
        assertFalse(TranscriptCleaner.isFiller("mamá"))
        assertFalse(TranscriptCleaner.isFiller("en"))
    }

    @Test
    fun spanishNumberWords() {
        assertEquals(20, SpanishNumbers.value(listOf("veinte")))
        assertEquals(23, SpanishNumbers.value(listOf("veintitrés")))
        assertEquals(35, SpanishNumbers.value(listOf("treinta", "y", "cinco")))
        assertNull(SpanishNumbers.value(listOf("veinte", "y", "cinco")))
        assertNull(SpanishNumbers.value(listOf("casa")))
    }

    @Test
    fun timesBecomeDigits() {
        assertEquals("pon una alarma a las 8:30", SpanishNumbers.normalize("pon una alarma a las ocho y media"))
        assertEquals("a las 7:15", SpanishNumbers.normalize("a las siete y cuarto"))
        assertEquals("a las 6:45", SpanishNumbers.normalize("a las siete menos cuarto"))
        assertEquals("a las 12:45", SpanishNumbers.normalize("a las una menos cuarto"))
        assertEquals("a las 9:20", SpanishNumbers.normalize("a las nueve y veinte"))
        assertEquals("a la 1", SpanishNumbers.normalize("a la una"))
        assertEquals("las 8 de la noche", SpanishNumbers.normalize("las ocho de la noche"))
        assertEquals("a las 10:00", SpanishNumbers.normalize("a las diez en punto"))
        // Sin pista de hora, no se toca.
        assertEquals("llévate las dos", SpanishNumbers.normalize("llévate las dos"))
        assertEquals("a las ocho y una amiga", SpanishNumbers.normalize("a las ocho y una amiga"))
    }

    @Test
    fun amountsBeforeUnitsBecomeDigits() {
        assertEquals("temporizador de 20 minutos", SpanishNumbers.normalize("temporizador de veinte minutos"))
        assertEquals("sube al 45 por ciento", SpanishNumbers.normalize("sube al cuarenta y cinco por ciento"))
        assertEquals("en un minuto", SpanishNumbers.normalize("en un minuto"))
        assertEquals("dame veinte", SpanishNumbers.normalize("dame veinte"))
    }

    @Test
    fun dictationGetsCapitalAndPeriodOnlyWithoutPunctuation() {
        assertEquals("Hola Ana, pero llego tarde.", TranscriptCleaner.punctuate("hola Ana pero llego tarde"))
        assertEquals("¿Dónde estás?", TranscriptCleaner.punctuate("dónde estás"))
        assertEquals("¿Por qué no vienes?", TranscriptCleaner.punctuate("por qué no vienes"))
        assertEquals("Ya llegué, gracias.", TranscriptCleaner.punctuate("ya llegué, gracias."))
        assertEquals("Que te vaya bien.", TranscriptCleaner.punctuate("que te vaya bien"))
        assertEquals("", TranscriptCleaner.punctuate("  "))
        assertEquals("Nos vemos a las 8:30.", TranscriptCleaner.dictation("eh nos vemos a las ocho y media"))
    }

    @Test
    fun correctionMapAppliesWholeWordsIgnoringCase() {
        val map = CorrectionMap(listOf(Correction("spotyfi", "Spotify"), Correction("jhon", "John")))
        assertEquals("abre Spotify y llama a John", map.apply("abre Spotyfi y llama a jhon"))
        assertEquals("spotyfidos", map.apply("spotyfidos"))
        assertEquals("", map.apply(""))
    }

    @Test
    fun correctionMapIsCappedAndForgetsTheLeastUsed() {
        val map = CorrectionMap(cap = 3)
        map.put(Correction("aa", "ab"))
        map.put(Correction("bb", "bc"))
        map.put(Correction("cc", "cd"))
        map.apply("aa")
        map.put(Correction("dd", "de"))
        assertEquals(3, map.size)
        assertEquals(listOf("cc", "aa", "dd"), map.entries().map { it.heard })
        map.remove("CC")
        assertEquals(2, map.size)
        // Lo mismo con otras mayúsculas no es una corrección.
        map.put(Correction("same", "Same"))
        map.put(Correction("x", "x"))
        assertEquals(2, map.size)
    }

    @Test
    fun learnsOnlySmallSimilarEdits() {
        assertEquals(Correction("Spotyfi", "Spotify"), CorrectionLearner.learn("abre Spotyfi por favor", "abre Spotify por favor"))
        assertEquals(Correction("Mari", "Marí"), CorrectionLearner.learn("dile a Mari que ya voy.", "Dile a Marí que ya voy."))
        // Reescribir no es corregir.
        assertNull(CorrectionLearner.learn("hola qué tal", "nos vemos mañana temprano"))
        assertNull(CorrectionLearner.learn("compra pan", "compra leche"))
        assertNull(CorrectionLearner.learn("igual", "igual"))
        assertNull(CorrectionLearner.learn("llego en 5 minutos", "llego en 6 minutos"))
        assertNull(CorrectionLearner.learn("a b c d e f", "a x y z w f"))
    }

    @Test
    fun vocabularyKeepsPriorityAndCap() {
        val words = VocabularyBuilder.build(listOf("Spotify"), listOf("Rosa"), listOf("rosa", "Ana", "x"), listOf("YouTube", "spotify"), cap = 4)
        assertEquals(listOf("Spotify", "Rosa", "Ana", "YouTube"), words)
        assertEquals(listOf("Rosa", "Lima"), VocabularyBuilder.names(listOf("Mi mamá se llama Rosa y vive en Lima", "Vivo en Google")))
    }

    @Test
    fun vocabularyPutsFavouritesFirstWithinTheCap() {
        val favourites = listOf("Milo J", "milo j", "Bad Bunny")
        val others = (1..150).map { "Palabra$it" }
        val words = VocabularyBuilder.build(listOf("Spotify"), others, emptyList(), emptyList(), favourites = favourites)
        assertEquals(listOf("Milo J", "Bad Bunny", "Spotify"), words.take(3))
        assertEquals(VocabularyBuilder.MAX, words.size)
        assertEquals(words.size, words.map { it.lowercase() }.toSet().size)
        // Con muchos favoritos, solo caben los huecos reservados y el resto sigue teniendo sitio.
        val many = (1..80).map { "Artista$it" }
        val capped = VocabularyBuilder.build(listOf("Spotify"), others, emptyList(), emptyList(), favourites = many)
        assertEquals(VocabularyBuilder.MAX, capped.size)
        assertEquals(many.take(VocabularyBuilder.RESERVED_FAVOURITES), capped.take(VocabularyBuilder.RESERVED_FAVOURITES))
        assertEquals("Spotify", capped[VocabularyBuilder.RESERVED_FAVOURITES])
        assertEquals(listOf("Spotify"), VocabularyBuilder.build(listOf("Spotify"), emptyList(), emptyList(), emptyList(), favourites = emptyList()))
    }

    @Test
    fun favouriteArtistsAreCleanedDedupedAndCapped() {
        assertEquals(listOf("Milo J", "Bad Bunny"), FavouriteArtists.clean(listOf("  Milo   J ", "milo j", "x", "", "Bad Bunny")))
        assertEquals(FavouriteArtists.MAX, FavouriteArtists.clean((1..100).map { "Artista $it" }).size)
    }

    @Test
    fun acceptsLearnedPairWhenMeantIsAFavouriteEvenIfNotSimilar() {
        assertFalse(CorrectionLearner.similar("nido joy", "Milo J"))
        assertNull(CorrectionLearner.learn("pon nido joy", "pon Milo J"))
        assertEquals(Correction("nido joy", "Milo J"), CorrectionLearner.learn("pon nido joy", "pon Milo J", listOf("milo j")))
        // Toda la frase dictada cambió pero lo querido es un favorito: se acepta.
        assertEquals(Correction("nido joy", "Milo J"), CorrectionLearner.learn("nido joy", "Milo J", listOf("Milo J")))
        // Sin ser favorito y sin parecerse, sigue sin aceptarse.
        assertNull(CorrectionLearner.learn("pon nido joy", "pon Rosalia", listOf("Milo J")))
    }

    @Test
    fun learnedPairKeepsTheWholePhraseNotOneWord() {
        val pair = CorrectionLearner.learn("pon nido joy en spotify", "pon Milo J en spotify", listOf("Milo J"))
        assertEquals(Correction("nido joy", "Milo J"), pair)
        val map = CorrectionMap(listOf(pair!!))
        assertEquals("pon Milo J", map.apply("pon nido joy"))
        // Una palabra suelta de la frase no se cambia.
        assertEquals("el joy", map.apply("el joy"))
    }

    @Test
    fun manualPairIsStoredWhole() {
        val pair = CorrectionLearner.manual("  nido   joy ", "Milo J")
        assertEquals(Correction("nido joy", "Milo J"), pair)
        assertEquals("pon Milo J", CorrectionMap(listOf(pair!!)).apply("pon Nido Joy"))
        assertNull(CorrectionLearner.manual("", "Milo J"))
        assertNull(CorrectionLearner.manual("milo j", "Milo J"))
        assertNull(CorrectionLearner.manual("123", "Milo J"))
    }

    @Test
    fun soundThresholdIsUnchangedForNormalRequests() {
        assertTrue(CorrectionLearner.similar("Spotyfi", "Spotify"))
        assertFalse(CorrectionLearner.similar("nido joy", "Milo J"))
        val requests = listOf("pon música tranquila" to "pon música relajante", "abre youtube" to "abre maps", "pon rock" to "pon jazz")
        requests.forEach { (heard, meant) -> assertNull(CorrectionLearner.learn(heard, meant, listOf("Milo J"))) }
    }

    @Test
    fun prefersTheAlternativeThatSoundsLikeAFavouriteElseTheFirst() {
        val favourites = listOf("Milo J")
        assertEquals("pon Milo J", ArtistPreference.pick(listOf("pon nido joy", "pon milo jay", "pon Milo J"), favourites))
        // Exacto gana a parecido.
        assertEquals("pon milo j", ArtistPreference.pick(listOf("pon milo jay", "pon milo j"), favourites))
        // Parecido gana a la primera.
        assertEquals("pon milo jay", ArtistPreference.pick(listOf("pon nido joy", "pon milo jay"), favourites))
        // Ninguna suena a un favorito: la primera.
        assertEquals("pon rock", ArtistPreference.pick(listOf("pon rock", "pon roca"), favourites))
        // Fuera de una orden de música no se toca.
        assertEquals("llama a nido joy", ArtistPreference.pick(listOf("llama a nido joy", "llama a milo j"), favourites))
        // Sin favoritos o una sola alternativa: la primera.
        assertEquals("pon nido joy", ArtistPreference.pick(listOf("pon nido joy", "pon milo j"), emptyList()))
        assertEquals("pon nido joy", ArtistPreference.pick(listOf("pon nido joy"), favourites))
        assertNull(ArtistPreference.pick(emptyList(), favourites))
    }
}
