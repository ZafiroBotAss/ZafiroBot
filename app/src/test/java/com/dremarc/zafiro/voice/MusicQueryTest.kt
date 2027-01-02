package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicQueryTest {
    private val known = listOf("Milo J", "Karol G", "Duki", "Grupo 5")

    @Test fun titleDeArtistIsSplit() {
        val r = MusicQuery.split("Luciérnagas de Milo J", known)
        assertEquals("Luciérnagas", r.title)
        assertEquals("Milo J", r.artist)
        assertEquals("Luciérnagas de ", r.artistPrefix)
        assertEquals(MusicRequest.FOCUS_AUDIO, r.focus)
    }

    @Test fun searchIntentExtrasCarryQueryTitleArtistAndFocus() {
        val extras = MusicQuery.split("Luciérnagas de Milo J", known).extras()
        assertEquals(
            mapOf(
                "android.intent.extra.focus" to "vnd.android.cursor.item/audio",
                "query" to "Luciérnagas de Milo J",
                "android.intent.extra.title" to "Luciérnagas",
                "android.intent.extra.artist" to "Milo J",
            ),
            extras,
        )
    }

    @Test fun knownArtistAloneIsAnArtistSearch() {
        val r = MusicQuery.split("milo j", known)
        assertEquals("Milo J", r.artist)
        assertNull(r.title)
        assertEquals(MusicRequest.FOCUS_ARTIST, r.focus)
        assertFalse(r.extras().containsKey("android.intent.extra.title"))
    }

    @Test fun plainTextIsAnUnstructuredSearch() {
        for (text in listOf("queen", "bohemian rhapsody", "")) {
            val r = MusicQuery.split(text, known)
            assertNull(text, r.title)
            assertNull(text, r.artist)
            assertEquals(MusicRequest.FOCUS_ANY, r.focus)
            assertEquals(mapOf("android.intent.extra.focus" to MusicRequest.FOCUS_ANY, "query" to text.trim()), r.extras())
        }
    }

    @Test fun lastDeWinsAndKnownArtistIsPreferred() {
        val r = MusicQuery.split("Canción de amor de Karol G", known)
        assertEquals("Canción de amor", r.title)
        assertEquals("Karol G", r.artist)
    }

    @Test fun unknownArtistStillSplitsWhenItLooksLikeOne() {
        val r = MusicQuery.split("Ella baila sola de Eslabon Armado", known)
        assertEquals("Ella baila sola", r.title)
        assertEquals("Eslabon Armado", r.artist)
    }

    @Test fun titlesThatJustContainDeAreNotSplit() {
        for (text in listOf("Lo mejor de la vida", "Lo que me gusta de los domingos por la tarde en casa", "de Milo J")) {
            val r = MusicQuery.split(text, known)
            assertNull(text, r.artist)
        }
    }

    @Test fun otherConnectorsAndAccentsWork() {
        assertEquals("Karol G", MusicQuery.split("Tusa by karol g", known).artist)
        assertEquals("Milo J", MusicQuery.split("Luciernagas del milo j", known).artist)
    }

    @Test fun artistPrefixRebuildsTheOrder() {
        val q = "Luciérnagas de 1000J"
        val r = MusicQuery.split(q, known)
        assertEquals("1000J", r.artist)
        assertEquals(q, r.artistPrefix + r.artist)
    }

    // ---- which app ----

    private val echo = "iad1tya.echo.music"
    private val spotify = "com.spotify.music"
    private val yt = PlaybackPolicy.YOUTUBE_PACKAGE

    @Test fun systemDefaultWinsThenRememberedThenFirstNonYouTube() {
        assertEquals(spotify, MusicAppChoice.pick(listOf(echo, spotify), systemDefault = spotify, remembered = echo))
        assertEquals(echo, MusicAppChoice.pick(listOf(spotify, echo), systemDefault = null, remembered = echo))
        assertEquals(spotify, MusicAppChoice.pick(listOf(yt, spotify, echo), systemDefault = null, remembered = null))
        assertEquals(yt, MusicAppChoice.pick(listOf(yt), systemDefault = null, remembered = null))
    }

    @Test fun staleChoicesAreIgnoredAndNoHandlersMeansNull() {
        assertEquals(echo, MusicAppChoice.pick(listOf(echo), systemDefault = "gone.app", remembered = "other.gone"))
        assertNull(MusicAppChoice.pick(emptyList(), spotify, spotify))
    }

    @Test fun deepLinksOnlyForKnownApps() {
        assertEquals("spotify:search:Luci%C3%A9rnagas%20de%20Milo%20J", MusicDeepLinks.search("com.spotify.music", "Luciérnagas de Milo J"))
        assertEquals(
            "https://music.youtube.com/search?q=Milo%20J",
            MusicDeepLinks.search("com.google.android.apps.youtube.music", "Milo J"),
        )
        assertNull(MusicDeepLinks.search("iad1tya.echo.music", "Milo J"))
        assertNull(MusicDeepLinks.search("com.spotify.music", " "))
    }

    // ---- only one play key, never when something else was already playing ----

    @Test fun nudgeOnlyOnceAndOnlyWhenNothingPlayed() {
        assertTrue(PlaybackPolicy.shouldNudge(wasActive = false, confirmed = false, alreadyNudged = false))
        assertFalse(PlaybackPolicy.shouldNudge(wasActive = true, confirmed = false, alreadyNudged = false))
        assertFalse(PlaybackPolicy.shouldNudge(wasActive = false, confirmed = true, alreadyNudged = false))
        assertFalse(PlaybackPolicy.shouldNudge(wasActive = false, confirmed = false, alreadyNudged = true))
    }
}
