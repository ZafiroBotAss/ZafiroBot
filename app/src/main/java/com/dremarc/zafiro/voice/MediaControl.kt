package com.dremarc.zafiro.voice

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.ZafiroNotificationListener
import kotlinx.coroutines.delay

/** Lo que suena según la sesión multimedia activa. */
data class NowPlaying(val title: String, val artist: String, val app: String)

/** Decisiones de música sin Android: qué tecla enviar y qué decir según lo que se sabe. */
object MediaControlLogic {

    /** Tecla que recibe el reproductor; null si la orden no es una tecla. */
    fun keyFor(action: MediaAction): Int? = when (action) {
        MediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
        MediaAction.RESUME -> KeyEvent.KEYCODE_MEDIA_PLAY
        MediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
        MediaAction.PREVIOUS, MediaAction.RESTART -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        MediaAction.STOP -> KeyEvent.KEYCODE_MEDIA_STOP
        MediaAction.VOLUME_UP, MediaAction.VOLUME_DOWN, MediaAction.MUTE, MediaAction.UNMUTE,
        MediaAction.WHAT_PLAYING -> null
    }

    fun pauseResult(wasActive: Boolean, stillActive: Boolean): ActionResult = when {
        !wasActive -> ActionResult(false, tr("No hay nada sonando."))
        stillActive -> ActionResult(false, tr("Lo pedí, pero sigue sonando."))
        else -> ActionResult(true, tr("Música en pausa."), detail = "")
    }

    fun stopResult(wasActive: Boolean, stillActive: Boolean): ActionResult = when {
        !wasActive -> ActionResult(false, tr("No hay nada sonando."))
        stillActive -> ActionResult(false, tr("Lo pedí, pero sigue sonando."))
        else -> ActionResult(true, tr("Música parada."), detail = "")
    }

    fun resumeResult(active: Boolean): ActionResult =
        if (active) ActionResult(true, tr("Continúo la música."), detail = "")
        else ActionResult(false, tr("No hay nada que continuar."))

    /** Solo se envía una tecla si suena algo o hay un reproductor abierto; si no, irían a ciegas. */
    fun canSend(active: Boolean, hasSession: Boolean): Boolean = active || hasSession

    /** Siguiente o anterior no se pueden comprobar: solo se dice que se pidió. */
    fun skipResult(next: Boolean, sent: Boolean = true): ActionResult = when {
        !sent -> ActionResult(false, tr("No hay nada sonando."))
        next -> ActionResult(true, tr("He pedido la siguiente canción."), detail = "")
        else -> ActionResult(true, tr("He pedido la canción anterior."), detail = "")
    }

    fun restartResult(sent: Boolean = true): ActionResult =
        if (sent) ActionResult(true, tr("He pedido volver al principio de la canción."), detail = "")
        else ActionResult(false, tr("No hay nada sonando."))

    fun volumeResult(up: Boolean, before: Int, after: Int): ActionResult {
        val moved = if (up) after > before else after < before
        return when {
            moved -> ActionResult(true, if (up) tr("Subo el volumen.") else tr("Bajo el volumen."), detail = "")
            up -> ActionResult(false, tr("El volumen ya está al máximo."))
            else -> ActionResult(false, tr("El volumen ya está al mínimo."))
        }
    }

    fun muteResult(mute: Boolean, muted: Boolean): ActionResult = when {
        mute && muted -> ActionResult(true, tr("Silencio la música."), detail = "")
        mute -> ActionResult(false, tr("No he podido silenciar la música."))
        !muted -> ActionResult(true, tr("Vuelvo a poner el sonido."), detail = "")
        else -> ActionResult(false, tr("No he podido quitar el silencio."))
    }

    /** Sin título no se inventa nada: si suena algo se dice que no se sabe qué es. */
    fun whatPlayingResult(info: NowPlaying?, active: Boolean, needsPermission: Boolean): ActionResult {
        if (info != null && info.title.isNotBlank()) return ActionResult(true, nowPlayingText(info))
        if (!active) return ActionResult(true, tr("No suena nada ahora."))
        val unknown = tr("Suena algo, pero no sé qué es.")
        val text = if (needsPermission) {
            unknown + " " + tr("Necesito el permiso de acceso a notificaciones para saber qué suena.")
        } else {
            unknown
        }
        return ActionResult(true, text)
    }

    private fun nowPlayingText(info: NowPlaying): String = with(info) {
        when {
            artist.isNotBlank() && app.isNotBlank() -> tr("Suena {0} de {1} en {2}.", title, artist, app)
            artist.isNotBlank() -> tr("Suena {0} de {1}.", title, artist)
            app.isNotBlank() -> tr("Suena {0} en {1}.", title, app)
            else -> tr("Suena {0}.", title)
        }
    }
}

/** Ejecuta órdenes de música con teclas de medios, volumen y la sesión activa. */
class MediaControl(private val context: Context) {

    private val audio: AudioManager
        get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    suspend fun perform(action: MediaAction): ActionResult = when (action) {
        MediaAction.PAUSE, MediaAction.STOP -> halt(action)
        MediaAction.RESUME -> resume()
        MediaAction.NEXT, MediaAction.PREVIOUS -> {
            val sent = MediaControlLogic.canSend(audio.isMusicActive, !sessions().isNullOrEmpty())
            if (sent) pressKey(action)
            MediaControlLogic.skipResult(next = action == MediaAction.NEXT, sent = sent)
        }
        MediaAction.RESTART -> {
            // La sesión que suena de verdad; sin ella, una sola pulsación de anterior si suena algo.
            val playing = playingSession()
            val active = audio.isMusicActive
            when {
                playing != null -> playing.transportControls.seekTo(0)
                active -> pressKey(action)
            }
            MediaControlLogic.restartResult(sent = playing != null || active)
        }
        MediaAction.VOLUME_UP, MediaAction.VOLUME_DOWN -> volume(up = action == MediaAction.VOLUME_UP)
        MediaAction.MUTE, MediaAction.UNMUTE -> mute(mute = action == MediaAction.MUTE)
        MediaAction.WHAT_PLAYING -> whatPlaying()
    }

    /** Pausa o parar: si no suena nada no envía nada; si suena, comprueba después. */
    private suspend fun halt(action: MediaAction): ActionResult {
        val wasActive = audio.isMusicActive
        if (wasActive) {
            pressKey(action)
            // Con fundido o búfer tarda en callar: se mira unas veces y se para en cuanto calla.
            var waited = 0L
            while (waited < HALT_WAIT_MS && audio.isMusicActive) {
                delay(POLL_MS)
                waited += POLL_MS
            }
        }
        val stillActive = audio.isMusicActive
        return if (action == MediaAction.STOP) {
            MediaControlLogic.stopResult(wasActive, stillActive)
        } else {
            MediaControlLogic.pauseResult(wasActive, stillActive)
        }
    }

    private suspend fun resume(): ActionResult {
        // Sin reproductor no se envía PLAY a ciegas: podría abrir la última app de música de fondo.
        val session = firstSession()
        if (session == null) return MediaControlLogic.resumeResult(audio.isMusicActive)
        session.transportControls.play()
        delay(SETTLE_MS)
        return MediaControlLogic.resumeResult(audio.isMusicActive)
    }

    private fun volume(up: Boolean): ActionResult {
        val before = audio.getStreamVolume(STREAM)
        val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        repeat(VOLUME_STEPS) { audio.adjustStreamVolume(STREAM, direction, AudioManager.FLAG_SHOW_UI) }
        return MediaControlLogic.volumeResult(up, before, audio.getStreamVolume(STREAM))
    }

    private fun mute(mute: Boolean): ActionResult {
        val direction = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        audio.adjustStreamVolume(STREAM, direction, AudioManager.FLAG_SHOW_UI)
        return MediaControlLogic.muteResult(mute, audio.isStreamMute(STREAM))
    }

    private fun whatPlaying(): ActionResult {
        val sessions = sessions()
        val playing = sessions?.let(::playing)
        val info = playing?.let {
            NowPlaying(
                title = metadata(it, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                artist = metadata(it, MediaMetadata.METADATA_KEY_ARTIST),
                app = appLabel(it.packageName),
            )
        }
        return MediaControlLogic.whatPlayingResult(info, audio.isMusicActive, needsPermission = sessions == null)
    }

    /** Envía la tecla de medios como un toque: bajada y subida. */
    private fun pressKey(action: MediaAction) {
        val key = MediaControlLogic.keyFor(action) ?: return
        val down = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(down, down, KeyEvent.ACTION_DOWN, key, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, key, 0))
    }

    /** Sesiones activas; null si Zafiro no tiene acceso a notificaciones. */
    private fun sessions(): List<MediaController>? = try {
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        manager.getActiveSessions(ComponentName(context, ZafiroNotificationListener::class.java))
    } catch (_: SecurityException) {
        null
    }

    private fun firstSession(): MediaController? = sessions()?.firstOrNull()

    private fun playingSession(): MediaController? = sessions()?.let(::playing)

    private fun playing(list: List<MediaController>): MediaController? =
        list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }

    private fun metadata(controller: MediaController, vararg keys: String): String {
        val data = controller.metadata ?: return ""
        return keys.firstNotNullOfOrNull { data.getString(it)?.takeIf(String::isNotBlank) }.orEmpty()
    }

    private fun appLabel(pkg: String): String {
        val pm = context.packageManager
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            ""
        }
    }

    private companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
        const val VOLUME_STEPS = 2
        const val SETTLE_MS = 600L
        const val HALT_WAIT_MS = 1_500L
        const val POLL_MS = 150L
    }
}
