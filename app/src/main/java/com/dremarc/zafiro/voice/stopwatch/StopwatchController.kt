package com.dremarc.zafiro.voice.stopwatch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dremarc.zafiro.i18n.tr

/** Resultado de una orden: texto en español para decir y estado resultante. */
data class StopwatchResult(val message: String, val state: StopwatchState)

/**
 * Cronómetro sin internet. El estado vive en SharedPreferences «stopwatch» (sin contenido del
 * usuario ni secretos), así que sobrevive a la muerte de la app. Sin servicio en primer plano:
 * una notificación en curso con cronómetro nativo, actualizada solo en cada cambio de estado.
 */
class StopwatchController(context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun state(): StopwatchState {
        val now = clock()
        return StopwatchState.restore(
            prefs.getString(K_STATUS, null), prefs.getLong(K_ACC, 0L), prefs.getLong(K_START, 0L), now,
        )
    }

    fun start(): StopwatchResult {
        val cur = state()
        if (cur.status != StopwatchStatus.IDLE) return done(cur, tr("El cronómetro ya está en marcha."), refresh = false)
        return done(cur.start(clock()), tr("Cronómetro en marcha."))
    }

    fun pause(): StopwatchResult {
        val cur = state()
        if (cur.status != StopwatchStatus.RUNNING) return done(cur, tr("El cronómetro no está en marcha."), refresh = false)
        val next = cur.pause(clock())
        return done(next, tr("Cronómetro en pausa en {0}.", StopwatchText.elapsed(next.accumulatedMs)))
    }

    fun resume(): StopwatchResult {
        val cur = state()
        if (cur.status != StopwatchStatus.PAUSED) return done(cur, tr("El cronómetro no está en pausa."), refresh = false)
        return done(cur.resume(clock()), tr("Seguimos con el cronómetro."))
    }

    fun reset(): StopwatchResult = done(state().reset(), tr("Cronómetro a cero."))

    fun stop(): StopwatchResult {
        val cur = state()
        if (cur.status == StopwatchStatus.IDLE) return done(cur, tr("No hay ningún cronómetro en marcha."), refresh = false)
        val (final, next) = cur.stop(clock())
        return done(next, tr("Cronómetro parado: {0}.", StopwatchText.elapsed(final)))
    }

    fun status(): StopwatchResult {
        val cur = state()
        val text = when (cur.status) {
            StopwatchStatus.IDLE -> tr("No hay ningún cronómetro en marcha.")
            StopwatchStatus.RUNNING -> tr("Lleva {0}.", StopwatchText.elapsed(cur.elapsedMs(clock())))
            StopwatchStatus.PAUSED -> tr("El cronómetro está en pausa en {0}.", StopwatchText.elapsed(cur.accumulatedMs))
        }
        return StopwatchResult(text, cur)
    }

    private fun done(next: StopwatchState, message: String, refresh: Boolean = true): StopwatchResult {
        if (!refresh) return StopwatchResult(message, next)
        prefs.edit()
            .putString(K_STATUS, next.status.name)
            .putLong(K_ACC, next.accumulatedMs)
            .putLong(K_START, next.segmentStartMs)
            .apply()
        val shown = render(next)
        val extra = if (!shown && next.status != StopwatchStatus.IDLE && !prefs.getBoolean(K_NOTICE, false)) {
            prefs.edit().putBoolean(K_NOTICE, true).apply()
            " " + tr("Sin permiso de notificaciones no puedo mostrarlo en pantalla, pero sigue contando.")
        } else ""
        return StopwatchResult(message + extra, next)
    }

    /** Pinta o quita la notificación. Devuelve false si hacía falta y no se pudo mostrar. */
    private fun render(s: StopwatchState): Boolean {
        val manager = app.getSystemService(NotificationManager::class.java)
        if (s.status == StopwatchStatus.IDLE) {
            manager.cancel(NOTIFICATION_ID)
            return true
        }
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return false
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Cronómetro"), NotificationManager.IMPORTANCE_LOW),
        )
        val now = clock()
        val running = s.status == StopwatchStatus.RUNNING
        val open = app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?.let { PendingIntent.getActivity(app, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val builder = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(tr("Cronómetro"))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, if (running) tr("Pausa") else tr("Seguir"), action(if (running) ACTION_PAUSE else ACTION_RESUME))
            .addAction(0, tr("Parar"), action(ACTION_STOP))
        if (running) {
            builder.setUsesChronometer(true).setShowWhen(true).setWhen(now - s.elapsedMs(now))
        } else {
            builder.setUsesChronometer(false).setShowWhen(false)
                .setContentText(tr("En pausa") + " " + StopwatchText.clock(s.accumulatedMs))
        }
        manager.notify(NOTIFICATION_ID, builder.build())
        return true
    }

    private fun action(name: String): PendingIntent = PendingIntent.getBroadcast(
        app,
        name.hashCode(),
        Intent(app, StopwatchActionReceiver::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val PREFS = "stopwatch"
        const val CHANNEL = "stopwatch"
        const val ACTION_PAUSE = "com.dremarc.zafiro.stopwatch.PAUSE"
        const val ACTION_RESUME = "com.dremarc.zafiro.stopwatch.RESUME"
        const val ACTION_STOP = "com.dremarc.zafiro.stopwatch.STOP"
        private const val NOTIFICATION_ID = 4200
        private const val K_STATUS = "status"
        private const val K_ACC = "accumulated_ms"
        private const val K_START = "segment_start_ms"
        private const val K_NOTICE = "notice_shown"
    }
}
