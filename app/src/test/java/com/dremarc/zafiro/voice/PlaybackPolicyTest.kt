package com.dremarc.zafiro.voice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {
    private val youtube = PlaybackPolicy.YOUTUBE_PACKAGE

    private fun confirm(wasActive: Boolean, vararg samples: Boolean): Boolean = runBlocking {
        var i = 0
        PlaybackPolicy.confirm(wasActive, { samples.getOrElse(i++) { false } }, pause = {})
    }

    @Test fun youtubeOpensExactVideo() =
        assertEquals(PlaybackRoute.YOUTUBE_VIDEO, PlaybackPolicy.route("Milo J", "youtube", youtube))

    @Test fun youtubeAsDefaultHandlerOpensExactVideo() =
        assertEquals(PlaybackRoute.YOUTUBE_VIDEO, PlaybackPolicy.route("Milo J", "", youtube))

    @Test fun youtubeNotInstalledStillUsesVideo() =
        assertEquals(PlaybackRoute.YOUTUBE_VIDEO, PlaybackPolicy.route("Milo J", "YouTube", null))

    @Test fun otherAppsUseSearchIntent() {
        assertEquals(PlaybackRoute.SEARCH_INTENT, PlaybackPolicy.route("Milo J", "spotify", "com.spotify.music"))
        assertEquals(
            PlaybackRoute.SEARCH_INTENT,
            PlaybackPolicy.route("Milo J", "youtube music", "com.google.android.apps.youtube.music"),
        )
        assertEquals(PlaybackRoute.SEARCH_INTENT, PlaybackPolicy.route("Milo J", "", null))
    }

    @Test fun blankQueryDoesNotPickAVideo() =
        assertEquals(PlaybackRoute.SEARCH_INTENT, PlaybackPolicy.route("", "youtube", youtube))

    @Test fun steadyAudioConfirms() = assertTrue(confirm(false, false, true, true, true))

    @Test fun beepDoesNotConfirm() = assertFalse(confirm(false, true, false, true, true, false))

    @Test fun silenceDoesNotConfirm() = assertFalse(confirm(false))

    @Test fun previousAudioCannotConfirm() = assertFalse(confirm(true, true, true, true))

    @Test fun unconfirmedNeverSaysPlaying() {
        val messages = listOf(
            PlaybackPolicy.searchIntentMessage("Milo J", "Spotify", false),
            PlaybackPolicy.searchIntentMessage("", null, false),
            PlaybackPolicy.videoMessage("Tema", "Milo J", false),
            PlaybackPolicy.resultsMessage("Milo J"),
        )
        messages.forEach { assertFalse(it, it.contains("Reproduciendo")) }
        assertEquals("Te muestro los resultados de Milo J.", messages.last())
    }

    @Test fun confirmedSaysPlaying() {
        assertEquals("Reproduciendo Milo J.", PlaybackPolicy.searchIntentMessage("Milo J", "Spotify", true))
        assertEquals("Reproduciendo Tema de Milo J.", PlaybackPolicy.videoMessage("Tema", "Milo J", true))
    }

    @Test fun launchedMusicAnswersListoAndNeverClaimsPlaying() {
        val search = PlaybackPolicy.searchIntentResult("Milo J", "Spotify")
        val video = PlaybackPolicy.videoResult("Tema", "Milo J")
        listOf(search, video).forEach {
            assertTrue(it.ok)
            assertEquals("", it.detail)
            assertEquals("Listo.", it.brief())
            assertFalse(it.message, it.message.contains("Reproduciendo"))
        }
        assertEquals("Le pedí a Spotify que reproduzca Milo J, pero no puedo confirmar que esté sonando.", search.message)
        assertEquals("Abriendo Tema de Milo J.", video.message)
    }

    @Test fun youtubeResultsPageAsksToPickOne() {
        val results = PlaybackPolicy.resultsResult("Milo J")
        assertEquals("Te muestro los resultados de Milo J.", results.message)
        assertEquals("Listo, elige uno.", results.brief())
    }

    @Test fun confirmationIsNeverPartOfTheAnswer() {
        // La comprobación corre después y solo decide un registro: el resultado ya no depende de ella.
        assertNull(PlaybackPolicy.searchIntentResult("x", null).spoken)
        assertFalse(PlaybackPolicy.searchIntentResult("x", null).message.contains("Reproduciendo"))
    }
}
