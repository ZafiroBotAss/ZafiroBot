package com.dremarc.zafiro.reminders

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.data.voice.TtsController
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Dice un aviso en voz alta con la voz elegida en Zafiro y se cierra al terminar.
 * Corre en primer plano unos segundos para que HyperOS no lo corte a mitad de frase,
 * y baja el volumen de la música mientras habla.
 */
class SpokenAlertService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = Channel<Pair<String, Boolean>>(Channel.UNLIMITED)
    private var tts: TtsController? = null
    private var focus: AudioFocusRequest? = null
    private var turn = 0L
    private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.ensureChannels(this)
        startForeground(NOTIFICATION_ID, foregroundNotification())
        scope.launch {
            while (true) {
                val next = withTimeoutOrNull(IDLE_MILLIS) { queue.receive() }
                if (next != null) say(next.first, next.second)
                // Si justo llegó otro aviso, el servicio sigue para leerlo.
                else if (stopSelfResult(lastStart)) break
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        val text = intent?.getStringExtra(EXTRA_TEXT).orEmpty()
        val requested = intent?.getBooleanExtra(EXTRA_REQUESTED, false) ?: false
        if (text.isNotBlank()) queue.trySend(text to requested)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        tts?.stop()
        tts?.shutdown()
        tts = null
        releaseFocus()
        super.onDestroy()
    }

    private suspend fun say(text: String, requested: Boolean) {
        val device = DeviceReader.quiet(this)
        // Se vuelve a mirar justo antes de hablar: pudo entrar una llamada o activarse No molestar.
        val decision = if (requested) SpeakPolicy.decideOnRequest(device)
        else ReminderRuntime.get(this).speakDecision(device)
        if (decision != SpeakDecision.SPEAK) return
        val speech = SpokenBriefing.forSpeech(text)
        if (speech.isBlank()) return
        val controller = tts ?: TtsController(this, (application as ZafiroApplication).container::voiceSpeaker).also { tts = it }
        takeFocus()
        val id = ++turn
        controller.speak(id, speech)
        // Espera al aviso de fin de la voz en vez de mirar cada poco.
        withTimeoutOrNull(MAX_SPEAK_MILLIS) {
            controller.speakingId.first { it != id.toString() }
        } ?: controller.stop()
        releaseFocus()
    }

    private fun takeFocus() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .build()
        audio.requestAudioFocus(request)
        focus = request
    }

    private fun releaseFocus() {
        val request = focus ?: return
        getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(request)
        focus = null
    }

    private fun foregroundNotification() =
        NotificationCompat.Builder(this, ReminderNotifications.CHANNEL_SPEAKING)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle(tr("Zafiro está leyendo un aviso"))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()

    companion object {
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_REQUESTED = "requested"
        private const val NOTIFICATION_ID = 4103
        private const val IDLE_MILLIS = 3_000L
        private const val MAX_SPEAK_MILLIS = 120_000L

        private fun intent(context: Context, text: String, requested: Boolean) =
            Intent(context, SpokenAlertService::class.java)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_REQUESTED, requested)

        /** Devuelve false si Android no dejó arrancar el servicio (entonces queda solo la notificación). */
        fun start(context: Context, text: String, requested: Boolean): Boolean = runCatching {
            context.startForegroundService(intent(context, text, requested))
            true
        }.getOrDefault(false)

        /** Para el botón «Escuchar» de la notificación: lo pulsa la persona, así que habla aunque haya silencio. */
        fun listenIntent(context: Context, text: String, requestCode: Int): PendingIntent =
            PendingIntent.getForegroundService(
                context,
                requestCode,
                intent(context, text, requested = true),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}
