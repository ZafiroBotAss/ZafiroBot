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
import android.media.AudioFormat
import android.media.AudioRecord
import com.dremarc.zafiro.system.BackgroundHealth
import com.dremarc.zafiro.system.Heartbeat
import android.media.MediaRecorder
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

    /** Zafiro volvió a primer plano: se reabre el micrófono por si Android lo tenía silenciado. */
    @Volatile private var reopenMic = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) {
            WakeWord.setEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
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

    private fun startInForeground() {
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
        val muted = WakeWord.state.value == WakeState.Muted
        val text = if (muted) tr("Android no me deja oír el micrófono. Toca aquí para volver a escuchar; si sigue igual, revisa que el micrófono no esté bloqueado.")
        else tr("Di «Zafiro» para hablarle. El audio no sale del teléfono.")
        val notification = NotificationCompat.Builder(this, CHANNEL_LISTEN)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(if (muted) tr("Zafiro no puede oírte") else tr("Zafiro te escucha"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .addAction(0, tr("Apagar"), turnOff)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_LISTEN, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_LISTEN, notification)
        }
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
        // Solo la voz cercana abre el grifo; con Lejos, como antes.
        val gate = ListenPrefs(this).gate()
        val confirm = WakeConfirm()
        val frame = ShortArray(WakeSpec.FRAME_SAMPLES)
        val bytes = ByteArray(WakeSpec.FRAME_SAMPLES * 2)
        val preroll = ArrayDeque<ByteArray>()
        var listening = false
        var listenFrames = 0
        val muted = MutedMicDetector()
        var micFailures = 0
        try {
            recognizer = synchronized(VoskRuntime) { org.vosk.Recognizer(model, WakeSpec.SAMPLE_RATE.toFloat(), WakeSpec.GRAMMAR) }
            while (running) {
                val paused = WakeWord.pauses.value.isNotEmpty() || voiceBusy()
                if (paused) {
                    // Micrófono libre para el panel o la voz de la app.
                    closeMic(record)
                    record = null
                    listening = false
                    gate.reset()
                    preroll.clear()
                    muted.reset()
                    show(WakeState.Paused)
                    Thread.sleep(250)
                    continue
                }
                if (reopenMic) {
                    reopenMic = false
                    closeMic(record)
                    record = null
                    muted.reset()
                }
                val mic = record ?: openMic()
                if (mic == null) {
                    // Quien lo usaba puede tardar en soltarlo: se reintenta antes de rendirse.
                    if (++micFailures >= WakeSpec.MIC_RETRIES) {
                        fail(tr("No se pudo abrir el micrófono"))
                        return
                    }
                    Thread.sleep(500)
                    continue
                }
                record = mic
                val read = mic.read(frame, 0, frame.size)
                if (read <= 0) {
                    // El sistema cortó la grabación: se abre otra.
                    if (read < 0) {
                        closeMic(mic)
                        record = null
                        if (++micFailures >= WakeSpec.MIC_RETRIES) {
                            fail(tr("No se pudo abrir el micrófono"))
                            return
                        }
                    }
                    Thread.sleep(50)
                    continue
                }
                micFailures = 0
                val noSound = muted.feed(frame, read) || (muted.onlyZeros && WakeWord.state.value == WakeState.Muted)
                show(if (noSound) WakeState.Muted else WakeState.Listening)
                if (!noSound) Heartbeat.mark(this, BackgroundHealth.WAKE)
                val chunk = toBytes(frame, read, bytes)
                gate.offer(rmsDb(frame, read), WakeSpec.FRAME_MS)
                val open = gate.speaking
                if (!listening) {
                    preroll.addLast(chunk)
                    while (preroll.size > WakeSpec.PREROLL_FRAMES) preroll.removeFirst()
                    if (!open) continue
                    listening = true
                    listenFrames = 0
                    confirm.reset()
                }
                val heard = synchronized(VoskRuntime) {
                    if (!VoskRuntime.isCurrent(model)) return@synchronized null
                    val rec = recognizer!!
                    var woke = false
                    val toFeed = if (preroll.isNotEmpty()) preroll.toList().also { preroll.clear() } else listOf(chunk)
                    for (data in toFeed) {
                        woke = if (rec.acceptWaveForm(data, data.size)) {
                            confirm.final(VoskText.final(rec.result))
                        } else {
                            confirm.partial(VoskText.partial(rec.partialResult))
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
                }
                if (heard) {
                    closeMic(mic)
                    record = null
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

    /** Publica el estado y, si cambia que se pueda oír o no, corrige la notificación. */
    private fun show(state: WakeState) {
        val before = WakeWord.state.value
        if (!running || before == state) return
        WakeWord.report(state)
        if (before == WakeState.Muted || state == WakeState.Muted) main.post { if (running) startInForeground() }
    }

    /** Micrófono y sus efectos se sueltan juntos. */
    private fun closeMic(record: AudioRecord?) {
        if (record == null) return
        effects?.release()
        effects = null
        runCatching { record.stop() }
        record.release()
    }

    @SuppressLint("MissingPermission")
    private fun openMic(): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(WakeSpec.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return null
        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                WakeSpec.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, WakeSpec.FRAME_SAMPLES * 2 * 4),
            )
        }.getOrNull() ?: return null
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        effects?.release()
        effects = MicEffects.attach(record.audioSessionId, echoCancel = false)
        return runCatching { record.startRecording(); record }.getOrElse {
            closeMic(record)
            null
        }
    }

    /**
     * Abre el panel manos libres. Orden: como asistente predeterminado (lo que Android permite desde
     * segundo plano); si no, directo si hay permiso de mostrarse sobre otras apps; si no, con un
     * aviso que se abre solo con la pantalla apagada y que se toca con ella encendida.
     */
    private fun openPanel() {
        val opened = ZafiroVoiceInteractionService.showFromWakeWord() || (
            Settings.canDrawOverlays(this) &&
                runCatching { startActivity(AssistantEntry.openVoiceIntent(this, handsFree = true)); true }.getOrDefault(false)
            )
        if (!opened) showOpenNotification()
        // Si el panel no llegó a abrirse, vuelve a escuchar en un rato.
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
        private const val CHANNEL_LISTEN = "wake_word"
        private const val CHANNEL_OPEN = "wake_open"
        private const val NOTIFICATION_LISTEN = 4101
        private const val NOTIFICATION_OPEN = 4102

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
