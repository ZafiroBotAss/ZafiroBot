package com.dremarc.zafiro.wake

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import com.dremarc.zafiro.system.BackgroundHealth
import com.dremarc.zafiro.system.Heartbeat
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.SystemClock
import android.util.Log
import com.dremarc.zafiro.overlay.OrbOverlayService
import com.dremarc.zafiro.overlay.OrbPrefs
import com.dremarc.zafiro.data.voice.NearFieldGate
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.data.voice.ListenPrefs
import com.dremarc.zafiro.data.voice.MicEffects
import com.dremarc.zafiro.data.voice.VoskRuntime
import com.dremarc.zafiro.data.voice.VoskText
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.AssistantEntry
import com.dremarc.zafiro.system.ZafiroVoiceInteractionService
import com.dremarc.zafiro.voice.VoiceStatus

/**
 * Escucha «Zafiro» en segundo plano con una notificación fija (Android cierra el micrófono de las
 * apps en segundo plano sin ella). El audio se analiza en el teléfono y se descarta al momento.
 */
class WakeWordService : Service() {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var worker: Thread? = null
    private var held = false
    private var effects: MicEffects? = null
    private val machine = WakeMachine(onChange = { from, to -> Log.d(TAG, "estado $from -> $to") })
    @Volatile private var osSilenced = false
    private var recordCallback: AudioManager.AudioRecordingCallback? = null
    private var mediaCheckedAt = 0L
    private var mediaPlaying = false
    private var foregroundFailureLogged = false
    private var mediaMode = WakeMediaMode.STRICT
    private val sleepGate = MediaSleepGate()

    /** Zafiro volvió a primer plano: se reabre el micrófono por si Android lo tenía silenciado. */
    @Volatile private var reopenMic = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) {
            WakeWord.setEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!startInForeground()) {
            WakeWord.report(WakeState.Off)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!WakeWord.canRun(this)) {
            WakeWord.report(WakeState.Failed(tr("Falta bajar Vosk o el permiso de micrófono")))
            stopSelf()
            return START_NOT_STICKY
        }
        if (worker?.isAlive != true) {
            running = true
            worker = Thread(::listenLoop, "zafiro-wake").apply { start() }
        } else if (WakeWord.state.value == WakeState.Muted) {
            reopenMic = true
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        worker = null
        main.removeCallbacksAndMessages(null)
        if (!panelAlive) WakeWord.resume(WakePause.PANEL)
        if (WakeWord.state.value !is WakeState.Failed) WakeWord.report(WakeState.Off)
        super.onDestroy()
    }

    private fun startInForeground(): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_LISTEN, tr("Escucha de «Zafiro»"), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        val turnOff = PendingIntent.getService(
            this, 1, Intent(this, WakeWordService::class.java).setAction(ACTION_TURN_OFF),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            this, 2, AssistantEntry.openVoiceIntent(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val (title, text) = when (WakeWord.state.value) {
            WakeState.Muted -> tr("Zafiro no puede oírte") to
                tr("Android no me deja oír el micrófono. Toca aquí para volver a escuchar; si sigue igual, revisa que el micrófono no esté bloqueado.")
            WakeState.Retrying -> tr("Zafiro no puede abrir el micrófono") to
                tr("Reintento con calma. Revisa que otra app no lo esté usando.")
            WakeState.Suspended -> tr("Escucha en pausa") to
                tr("Otra app está usando el micrófono. Sigo cuando lo suelte.")
            WakeState.Paused -> tr("Escucha en pausa") to
                tr("Zafiro está usando el micrófono; vuelvo a escuchar en cuanto termine.")
            WakeState.MediaPaused -> tr("Escucha en pausa") to tr("En pausa mientras suena un video o música")
            else -> tr("Escuchando «Zafiro»") to tr("Di «Zafiro» para hablarle. El audio no sale del teléfono.")
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_LISTEN)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .addAction(0, tr("Apagar"), turnOff)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_LISTEN, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_LISTEN, notification)
            }
            true
        } catch (e: Exception) {
            if (!foregroundFailureLogged) {
                foregroundFailureLogged = true
                Log.w(TAG, "no se pudo pasar a primer plano: ${e.javaClass.simpleName}")
            }
            showPausedNotification(manager, open)
            false
        }
    }

    private fun showPausedNotification(manager: NotificationManager, open: PendingIntent) {
        val text = tr("No pude seguir escuchando en segundo plano. Toca aquí para abrir Zafiro y volver a activarla.")
        val notification = NotificationCompat.Builder(this, CHANNEL_LISTEN)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(tr("Escucha en pausa"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { manager.notify(NOTIFICATION_PAUSED, notification) }
    }

    /** ¿Otra parte de Zafiro está usando la voz? Entonces no se escucha la palabra. */
    private fun voiceBusy(): Boolean {
        val container = (application as? ZafiroApplication)?.container ?: return false
        val voice = container.voiceIfCreated() ?: return false
        // En error no hay nada en marcha: no debe dejar la escucha parada.
        return voice.state.value.status != VoiceStatus.Idle && voice.state.value.status != VoiceStatus.Error
    }

    @SuppressLint("MissingPermission")
    private fun listenLoop() {
        WakeWord.report(WakeState.Loading)
        val model = try {
            VoskRuntime.hold(this).also { held = true }
        } catch (e: Throwable) {
            fail(tr("No se pudo cargar Vosk: {0}", e.message))
            return
        }
        var recognizer: org.vosk.Recognizer? = null
        var record: AudioRecord? = null
        val gate = ListenPrefs(this).gate()
        val confirm = WakeConfirm()
        val frame = ShortArray(WakeSpec.FRAME_SAMPLES)
        val bytes = ByteArray(WakeSpec.FRAME_SAMPLES * 2)
        val preroll = ArrayDeque<ByteArray>()
        var listening = false
        var onset = false
        var listenFrames = 0
        val muted = MutedMicDetector()
        try {
            recognizer = synchronized(VoskRuntime) {
                org.vosk.Recognizer(model, WakeSpec.SAMPLE_RATE.toFloat(), WakeSpec.GRAMMAR).also { it.setWords(true) }
            }
            while (running) {
                val paused = WakeWord.pauses.value.isNotEmpty() || voiceBusy()
                if (paused) {
                    closeMic(record)
                    record = null
                    listening = false
                    gate.reset()
                    preroll.clear()
                    muted.reset()
                    machine.released()
                    show(WakeState.Paused)
                    Thread.sleep(250)
                    continue
                }
                val sleepNow = SystemClock.elapsedRealtime()
                val mediaNow = isMediaPlaying()
                if (sleepGate.sleeping(mediaMode, mediaNow, sleepNow)) {
                    closeMic(record)
                    record = null
                    listening = false
                    gate.reset()
                    preroll.clear()
                    muted.reset()
                    machine.released()
                    show(WakeState.MediaPaused)
                    Thread.sleep(250)
                    continue
                }
                machine.reacquired()
                if (reopenMic) {
                    reopenMic = false
                    closeMic(record)
                    record = null
                    muted.reset()
                }
                val mic = record ?: openMic()
                if (mic == null) {
                    val wait = machine.micFailed()
                    if (machine.shouldNotify()) show(WakeState.Retrying)
                    Log.d(TAG, "micrófono no disponible, reintento en ${wait} ms")
                    waitCalmly(wait)
                    continue
                }
                record = mic
                val read = mic.read(frame, 0, frame.size)
                if (read <= 0) {
                    if (read < 0) {
                        closeMic(mic)
                        record = null
                        val wait = machine.micFailed()
                        if (machine.shouldNotify()) show(WakeState.Retrying)
                        Log.d(TAG, "lectura fallida ($read), reintento en ${wait} ms")
                        waitCalmly(wait)
                    } else {
                        Thread.sleep(50)
                    }
                    continue
                }
                machine.frameRead()
                val playing = isMediaPlaying()
                val media = WakeMediaPolicy.applyMediaRules(mediaMode, playing)
                val needed = WakeSpec.SAMPLE_RATE * MutedPolicy.seconds(playing)
                val noSound = muted.feed(frame, read, needed) || (muted.onlyZeros && WakeWord.state.value == WakeState.Muted)
                if (noSound && osSilenced) {
                    machine.suspended(true)
                    if (machine.shouldNotify()) Log.d(TAG, "micrófono en uso por otra app")
                    show(WakeState.Suspended)
                } else {
                    if (!noSound) machine.suspended(false)
                    show(if (noSound) WakeState.Muted else WakeState.Listening)
                }
                if (!noSound) Heartbeat.mark(this, BackgroundHealth.WAKE)
                val chunk = toBytes(frame, read, bytes)
                val now = SystemClock.elapsedRealtime()
                val guard = WakeWord.guard
                gate.adjust(guard.extraMarginDb(media, now), guard.extraStartMs(media), media)
                val event = gate.offer(rmsDb(frame, read), WakeSpec.FRAME_MS)
                val open = gate.speaking
                if (!listening) {
                    preroll.addLast(chunk)
                    while (preroll.size > WakeSpec.PREROLL_FRAMES) preroll.removeFirst()
                    if (!open) continue
                    listening = true
                    onset = event == NearFieldGate.Event.START
                    listenFrames = 0
                    confirm.reset()
                    machine.gateOpened()
                }
                val heard = synchronized(VoskRuntime) {
                    if (!VoskRuntime.isCurrent(model)) return@synchronized null
                    val rec = recognizer!!
                    var woke = false
                    val toFeed = if (preroll.isNotEmpty()) preroll.toList().also { preroll.clear() } else listOf(chunk)
                    for (data in toFeed) {
                        val isFinal = rec.acceptWaveForm(data, data.size)
                        val raw = if (isFinal) rec.result else rec.partialResult
                        val text = if (isFinal) VoskText.final(raw) else VoskText.partial(raw)
                        val candidate = if (isFinal) confirm.final(text) else confirm.partial(text)
                        if (candidate) {
                            if (guard.accept(media, GrammarMatch.exact(text), onset, isFinal, now)) {
                                val verdict = WakeConfidence.verdict(if (isFinal) WakeConfidence.parse(raw) else WakeConf.Missing, media)
                                Log.d(TAG, WakeConfidence.logLine(verdict.conf, media, verdict.accepted, verdict.reason))
                                woke = verdict.accepted
                            } else if (isFinal) {
                                Log.d(TAG, WakeConfidence.logLine(null, media, false, "guarda_medios"))
                            }
                        }
                        if (woke) break
                    }
                    woke
                }
                if (heard == null) {
                    fail(tr("Vosk se borró o se descargó"))
                    return
                }
                listenFrames++
                val done = heard || !open || listenFrames >= WakeSpec.LISTEN_MAX_FRAMES
                if (done) {
                    synchronized(VoskRuntime) { if (VoskRuntime.isCurrent(model)) recognizer!!.reset() }
                    listening = false
                    gate.reset()
                    preroll.clear()
                    machine.gateClosed()
                }
                if (heard) {
                    guard.onTrigger(media)
                    Log.d(TAG, "activada (medios=$media)")
                    closeMic(mic)
                    record = null
                    machine.released()
                    WakeWord.pause(WakePause.PANEL)
                    main.post { openPanel() }
                }
            }
        } catch (_: InterruptedException) {
        } catch (e: Throwable) {
            fail(tr("La escucha se detuvo: {0}", e.message))
        } finally {
            closeMic(record)
            synchronized(VoskRuntime) { if (VoskRuntime.isCurrent(model)) runCatching { recognizer?.close() } }
            if (held) {
                VoskRuntime.release()
                held = false
            }
        }
    }

    private fun waitCalmly(ms: Long) {
        val end = SystemClock.elapsedRealtime() + ms
        while (running && SystemClock.elapsedRealtime() < end && WakeWord.pauses.value.isEmpty()) Thread.sleep(250)
    }

    private fun isMediaPlaying(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - mediaCheckedAt >= MEDIA_CHECK_MS) {
            mediaCheckedAt = now
            mediaMode = WakeWord.mediaMode(this)
            mediaPlaying = runCatching {
                val audio = getSystemService(AudioManager::class.java)
                audio.isMusicActive || audio.activePlaybackConfigurations.any {
                    val usage = it.audioAttributes.usage
                    usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME
                }
            }.getOrDefault(false)
        }
        return mediaPlaying
    }

    private fun noticeKey(state: WakeState): Int = when (state) {
        WakeState.Muted -> 1
        WakeState.Retrying -> 2
        WakeState.Suspended -> 3
        WakeState.Paused -> 4
        WakeState.MediaPaused -> 5
        else -> 0
    }

    private fun show(state: WakeState) {
        val before = WakeWord.state.value
        if (!running || before == state) return
        WakeWord.report(state)
        if (noticeKey(before) != noticeKey(state)) main.post { if (running) startInForeground() }
    }

    private fun closeMic(record: AudioRecord?) {
        if (record == null) return
        effects?.release()
        effects = null
        recordCallback?.let { callback -> runCatching { getSystemService(AudioManager::class.java).unregisterAudioRecordingCallback(callback) } }
        recordCallback = null
        osSilenced = false
        runCatching { record.stop() }
        record.release()
    }

    @SuppressLint("MissingPermission")
    private fun openMic(): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(WakeSpec.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return null
        val aec = AcousticEchoCanceler.isAvailable()
        var record: AudioRecord? = null
        var chosen: MicSourceChoice? = null
        for (choice in MicSourcePlan.candidates(aec)) {
            val source = if (choice == MicSourceChoice.VOICE_COMMUNICATION) MediaRecorder.AudioSource.VOICE_COMMUNICATION
            else MediaRecorder.AudioSource.VOICE_RECOGNITION
            val attempt = runCatching {
                AudioRecord(
                    source,
                    WakeSpec.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuffer, WakeSpec.FRAME_SAMPLES * 2 * 4),
                )
            }.getOrNull() ?: continue
            if (attempt.state == AudioRecord.STATE_INITIALIZED) {
                record = attempt
                chosen = choice
                break
            }
            attempt.release()
        }
        if (record == null) return null
        effects?.release()
        val attached = MicEffects.attach(record.audioSessionId, echoCancel = true)
        effects = attached
        Log.d(TAG, "micrófono $chosen, eco disponible=$aec activo=${attached.echoOn}, ruido activo=${attached.noiseOn}")
        watchSilencing(record)
        return runCatching { record.startRecording(); record }.getOrElse {
            closeMic(record)
            null
        }
    }

    private fun watchSilencing(record: AudioRecord) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<android.media.AudioRecordingConfiguration>) {
                val mine = configs.firstOrNull { it.clientAudioSessionId == record.audioSessionId }
                osSilenced = mine?.isClientSilenced == true
            }
        }
        recordCallback = callback
        runCatching { getSystemService(AudioManager::class.java).registerAudioRecordingCallback(callback, main) }
    }

    /**
     * Abre el panel manos libres. Orden: como asistente predeterminado (lo que Android permite desde
     * segundo plano); si no, directo si hay permiso de mostrarse sobre otras apps; si no, con un
     * aviso que se abre solo con la pantalla apagada y que se toca con ella encendida.
     */
    private fun openPanel() {
        val orb = OrbPrefs(this)
        val canDraw = orb.canDraw()
        val direct = {
            canDraw && runCatching { startActivity(AssistantEntry.openVoiceIntent(this, handsFree = true)); true }.getOrDefault(false)
        }
        val opened = when (WakeRouting.route(canDraw, orb.enabled, ZafiroVoiceInteractionService.active != null)) {
            WakeRoute.ORB -> OrbOverlayService.start(this) || direct()
            WakeRoute.ASSISTANT_PANEL -> ZafiroVoiceInteractionService.showFromWakeWord() || direct()
            WakeRoute.DIRECT_PANEL -> direct()
            WakeRoute.NOTIFICATION -> false
        }
        if (!opened) showOpenNotification()
        main.postDelayed({ if (!panelAlive) WakeWord.resume(WakePause.PANEL) }, WakeSpec.PANEL_GRACE_MS)
    }

    private fun showOpenNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_OPEN, tr("Abrir Zafiro al llamarlo"), NotificationManager.IMPORTANCE_HIGH),
        )
        val intent = PendingIntent.getActivity(
            this, 3, AssistantEntry.openVoiceIntent(this, handsFree = true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_OPEN)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(tr("¿Me llamaste?"))
            .setContentText(tr("Toca para hablar con Zafiro"))
            .setCategory(Notification.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(intent)
            .setFullScreenIntent(intent, true)
            .setAutoCancel(true)
            .setTimeoutAfter(WakeSpec.PANEL_GRACE_MS)
            .build()
        manager.notify(NOTIFICATION_OPEN, notification)
    }

    private fun fail(message: String) {
        WakeWord.report(WakeState.Failed(message))
        running = false
        main.post { stopSelf() }
    }

    companion object {
        const val ACTION_TURN_OFF = "com.dremarc.zafiro.wake.TURN_OFF"
        private const val TAG = "ZafiroWake"
        private const val MEDIA_CHECK_MS = 500L
        private const val CHANNEL_LISTEN = "wake_word"
        private const val CHANNEL_OPEN = "wake_open"
        private const val NOTIFICATION_LISTEN = 4101
        private const val NOTIFICATION_OPEN = 4102
        private const val NOTIFICATION_PAUSED = 4103

        /** Lo marca el panel de voz mientras está abierto. */
        @Volatile
        var panelAlive = false

        fun clearOpenNotification(context: Context) {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_OPEN)
        }

        private fun toBytes(samples: ShortArray, count: Int, out: ByteArray): ByteArray {
            for (i in 0 until count) {
                val s = samples[i].toInt()
                out[2 * i] = (s and 0xff).toByte()
                out[2 * i + 1] = ((s shr 8) and 0xff).toByte()
            }
            return out.copyOf(count * 2)
        }
    }
}
