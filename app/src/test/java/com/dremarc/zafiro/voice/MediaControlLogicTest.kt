package com.dremarc.zafiro.voice

import android.view.KeyEvent
import com.dremarc.zafiro.i18n.I18n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MediaControlLogicTest {

    @Before
    fun spanish() = I18n.use(I18n.BASE, emptyMap())

    @Test
    fun transportActionsMapToMediaKeys() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_PAUSE, MediaControlLogic.keyFor(MediaAction.PAUSE))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY, MediaControlLogic.keyFor(MediaAction.RESUME))
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, MediaControlLogic.keyFor(MediaAction.NEXT))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, MediaControlLogic.keyFor(MediaAction.PREVIOUS))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, MediaControlLogic.keyFor(MediaAction.RESTART))
        assertEquals(KeyEvent.KEYCODE_MEDIA_STOP, MediaControlLogic.keyFor(MediaAction.STOP))
    }

    @Test
    fun volumeMuteAndWhatPlayingSendNoKey() {
        listOf(MediaAction.VOLUME_UP, MediaAction.VOLUME_DOWN, MediaAction.MUTE, MediaAction.UNMUTE, MediaAction.WHAT_PLAYING)
            .forEach { assertNull(it.name, MediaControlLogic.keyFor(it)) }
    }

    @Test
    fun pauseWithNothingPlayingSaysSoAndIsNotASuccess() {
        val result = MediaControlLogic.pauseResult(wasActive = false, stillActive = false)
        assertFalse(result.ok)
        assertEquals("No hay nada sonando.", result.message)
    }

    @Test
    fun pauseClaimsSuccessOnlyWhenPlaybackStopped() {
        assertEquals(ActionResult(true, "Música en pausa.", ""), MediaControlLogic.pauseResult(wasActive = true, stillActive = false))
        assertEquals(ActionResult(false, "Lo pedí, pero sigue sonando."), MediaControlLogic.pauseResult(wasActive = true, stillActive = true))
    }

    @Test
    fun stopClaimsSuccessOnlyWhenPlaybackStopped() {
        assertEquals(ActionResult(false, "No hay nada sonando."), MediaControlLogic.stopResult(wasActive = false, stillActive = false))
        assertEquals(ActionResult(true, "Música parada.", ""), MediaControlLogic.stopResult(wasActive = true, stillActive = false))
        assertEquals(ActionResult(false, "Lo pedí, pero sigue sonando."), MediaControlLogic.stopResult(wasActive = true, stillActive = true))
    }

    @Test
    fun resumeOnlyClaimsContinuationWhenMusicIsActive() {
        assertEquals(ActionResult(true, "Continúo la música.", ""), MediaControlLogic.resumeResult(active = true))
        assertEquals(ActionResult(false, "No hay nada que continuar."), MediaControlLogic.resumeResult(active = false))
    }

    @Test
    fun skipAndRestartOnlyReportWhatWasRequested() {
        assertEquals(ActionResult(true, "He pedido la siguiente canción.", ""), MediaControlLogic.skipResult(next = true))
        assertEquals(ActionResult(true, "He pedido la canción anterior.", ""), MediaControlLogic.skipResult(next = false))
        assertTrue(MediaControlLogic.restartResult().message.startsWith("He pedido"))
    }

    @Test
    fun skipAndRestartWithNothingPlayingSendNoKeyAndSaySo() {
        assertFalse(MediaControlLogic.canSend(active = false, hasSession = false))
        assertTrue(MediaControlLogic.canSend(active = true, hasSession = false))
        assertTrue(MediaControlLogic.canSend(active = false, hasSession = true))
        assertEquals(ActionResult(false, "No hay nada sonando."), MediaControlLogic.skipResult(next = true, sent = false))
        assertEquals(ActionResult(false, "No hay nada sonando."), MediaControlLogic.skipResult(next = false, sent = false))
        assertEquals(ActionResult(false, "No hay nada sonando."), MediaControlLogic.restartResult(sent = false))
    }

    @Test
    fun volumeClaimsChangeOnlyWhenLevelMoved() {
        assertEquals(ActionResult(true, "Subo el volumen.", ""), MediaControlLogic.volumeResult(up = true, before = 5, after = 6))
        assertEquals(ActionResult(true, "Bajo el volumen.", ""), MediaControlLogic.volumeResult(up = false, before = 5, after = 4))
        assertEquals(ActionResult(false, "El volumen ya está al máximo."), MediaControlLogic.volumeResult(up = true, before = 15, after = 15))
        assertEquals(ActionResult(false, "El volumen ya está al mínimo."), MediaControlLogic.volumeResult(up = false, before = 0, after = 0))
    }

    @Test
    fun muteReportsWhatTheSystemSays() {
        assertEquals(ActionResult(true, "Silencio la música.", ""), MediaControlLogic.muteResult(mute = true, muted = true))
        assertEquals(ActionResult(false, "No he podido silenciar la música."), MediaControlLogic.muteResult(mute = true, muted = false))
        assertEquals(ActionResult(true, "Vuelvo a poner el sonido.", ""), MediaControlLogic.muteResult(mute = false, muted = false))
        assertEquals(ActionResult(false, "No he podido quitar el silencio."), MediaControlLogic.muteResult(mute = false, muted = true))
    }

    @Test
    fun whatPlayingWithNothingSoundingInventsNoTrack() {
        val result = MediaControlLogic.whatPlayingResult(null, active = false, needsPermission = true)
        assertEquals("No suena nada ahora.", result.message)
        assertFalse(result.message.contains("permiso"))
    }

    @Test
    fun whatPlayingWithoutAccessAdmitsIgnoranceAndNamesWhatIsMissing() {
        val result = MediaControlLogic.whatPlayingResult(null, active = true, needsPermission = true)
        assertEquals(
            "Suena algo, pero no sé qué es. Necesito el permiso de acceso a notificaciones para saber qué suena.",
            result.message,
        )
    }

    @Test
    fun whatPlayingWithAudioButNoSessionAdmitsIgnorance() {
        val result = MediaControlLogic.whatPlayingResult(null, active = true, needsPermission = false)
        assertEquals("Suena algo, pero no sé qué es.", result.message)
    }

    @Test
    fun whatPlayingWithBlankTitleIsNotPresentedAsKnown() {
        val result = MediaControlLogic.whatPlayingResult(NowPlaying("", "Queen", "Spotify"), active = true, needsPermission = false)
        assertEquals("Suena algo, pero no sé qué es.", result.message)
    }

    @Test
    fun whatPlayingNamesTitleArtistAndAppWhenKnown() {
        assertEquals(
            "Suena Bohemian Rhapsody de Queen en Spotify.",
            MediaControlLogic.whatPlayingResult(NowPlaying("Bohemian Rhapsody", "Queen", "Spotify"), active = true, needsPermission = false).message,
        )
        assertEquals(
            "Suena Bohemian Rhapsody de Queen.",
            MediaControlLogic.whatPlayingResult(NowPlaying("Bohemian Rhapsody", "Queen", ""), active = true, needsPermission = false).message,
        )
        assertEquals(
            "Suena Lofi en Spotify.",
            MediaControlLogic.whatPlayingResult(NowPlaying("Lofi", "", "Spotify"), active = true, needsPermission = false).message,
        )
        assertEquals(
            "Suena Lofi.",
            MediaControlLogic.whatPlayingResult(NowPlaying("Lofi", "", ""), active = false, needsPermission = false).message,
        )
    }

    @Test
    fun everyDoneCommandSpeaksJustListoButKeepsTheFullMessage() {
        val done = listOf(
            MediaControlLogic.pauseResult(wasActive = true, stillActive = false),
            MediaControlLogic.stopResult(wasActive = true, stillActive = false),
            MediaControlLogic.resumeResult(active = true),
            MediaControlLogic.skipResult(next = true),
            MediaControlLogic.restartResult(),
            MediaControlLogic.volumeResult(up = true, before = 1, after = 2),
            MediaControlLogic.muteResult(mute = true, muted = true),
        )
        done.forEach {
            assertEquals(it.message, "", it.detail)
            assertEquals("Listo.", it.brief())
            assertTrue(it.message.length > "Listo.".length)
        }
    }

    @Test
    fun failuresAndQuestionsKeepTheirOwnText() {
        val others = listOf(
            MediaControlLogic.pauseResult(wasActive = false, stillActive = false),
            MediaControlLogic.volumeResult(up = true, before = 15, after = 15),
            MediaControlLogic.whatPlayingResult(NowPlaying("Lofi", "", ""), active = true, needsPermission = false),
            MediaControlLogic.whatPlayingResult(null, active = false, needsPermission = false),
        )
        others.forEach {
            assertNull(it.message, it.detail)
            assertNull(it.brief())
        }
    }
}
