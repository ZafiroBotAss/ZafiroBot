package com.dremarc.zafiro.voice

import com.dremarc.zafiro.voice.NameResolver.Candidate
import com.dremarc.zafiro.voice.NameResolver.Resolution
import java.text.Normalizer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the cached / single-pass implementations to the original slow behavior. */
class SpeedPassEquivalenceTest {
    private fun slowFold(text: String): String = buildString(text.length) {
        for (c in text) append(Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
    }

    @Test fun foldMatchesPerCharNormalizerOnAccentsAndSymbols() {
        for (s in listOf("Canción ÁÉÍÓÚ Ñandú", "Ünï çödé ǅ İstanbul", "a\u0301b", "日本語 ß ﬁ Ω", "", "ABC xyz 123 ¿Qué?")) {
            assertEquals(s, slowFold(s), fold(s))
        }
    }

    @Test fun resolveWithAliasesAndFirstNamesStaysStableAcrossCachedCalls() {
        val list = listOf(
            Candidate("José Luis", listOf("Pepe")),
            Candidate("Josefa", listOf("Pepa Lopez")),
            Candidate("Luisa Gómez"),
            Candidate("Luis Pérez"),
        )
        val first = NameResolver.resolve("pepe", list)
        assertEquals(Resolution.Sure("José Luis"), first)
        assertEquals(first, NameResolver.resolve("pepe", list.toList()))
        assertEquals(Resolution.Sure("Luisa Gómez"), NameResolver.resolve("luisa", list, byFirstName = true))
        assertEquals(Resolution.Sure("Luis Pérez"), NameResolver.resolve("luis", list, byFirstName = true))
    }

    @Test fun resolveSeesChangedCandidateContentWithSameListInstance() {
        val list = mutableListOf(Candidate("Karol G"))
        assertEquals(Resolution.Sure("Karol G"), NameResolver.resolve("carol g", list))
        list[0] = Candidate("Duki")
        assertEquals(Resolution.None, NameResolver.resolve("carol g", list))
    }

    @Test fun appMatcherAndMusicSplitUseCurrentListContent() {
        val apps = mutableListOf("YouTube" to "com.yt")
        assertEquals(AppMatch.Found("YouTube" to "com.yt"), AppMatcher.resolve("youtube", apps))
        apps[0] = "Spotify" to "com.sp"
        assertEquals(AppMatch.None, AppMatcher.resolve("youtube", apps))
        val known = mutableListOf("Milo J")
        assertEquals("Milo J", MusicQuery.split("Luciérnagas de milo j", known).artist)
        known[0] = "Duki"
        assertEquals("milo j", MusicQuery.split("Luciérnagas de milo j", known).artist)
    }
}
