package com.dremarc.zafiro.data.radar

import com.dremarc.zafiro.i18n.tr
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dremarc.zafiro.ZafiroApplication
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Programa avisos con WorkManager: sobreviven a reinicios; Android puede retrasarlos unos minutos. */
internal object RadarScheduler {
    private const val DAILY = "radar-daily"
    const val KEY_ID = "id"

    fun scheduleReminder(context: Context, reminder: Reminder) {
        val delay = (reminder.at - System.currentTimeMillis()).coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_ID to reminder.id))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("reminder-${reminder.id}", ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelReminder(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork("reminder-$id")
    }

    fun scheduleDaily(context: Context, enabled: Boolean, first: ZonedDateTime) {
        val manager = WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork(DAILY)
            return
        }
        val request = PeriodicWorkRequestBuilder<DailyWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(ZonedDateTime.now(), first).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        manager.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }
}

internal object RadarNotifications {
    private const val CHANNEL = "radar"

    /** Crear el canal con la app visible hace que Android 13+ pida el permiso de notificaciones. */
    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Radar y recordatorios"), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    fun enabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun show(context: Context, id: Int, title: String, text: String) {
        createChannel(context)
        if (!enabled(context)) return
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // En la pantalla de bloqueo no se muestra el contenido.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val radar = (applicationContext as ZafiroApplication).container.radar
        val id = inputData.getString(RadarScheduler.KEY_ID) ?: return Result.failure()
        val reminder = radar.data.value.reminders.firstOrNull { it.id == id } ?: return Result.success()
        RadarNotifications.show(applicationContext, id.hashCode(), tr("Recordatorio"), reminder.text)
        radar.forgetReminder(id)
        return Result.success()
    }
}

/** Resumen diario: solo APIs gratis y datos ya guardados. No gasta el plan de Claude. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val radar = (applicationContext as ZafiroApplication).container.radar
        val briefing = radar.updateBriefing()
        val data = radar.data.value
        val lines = listOfNotNull(
            briefing.weather?.let { "${briefing.city}: $it" },
            briefing.dollar,
            briefing.holiday?.let { tr("Feriado: {0}", it) },
            data.reminders.size.takeIf { it > 0 }?.let { tr("Recordatorios: {0}", it) },
            data.items.size.takeIf { it > 0 }?.let { tr("Pendientes guardados: {0}", it) },
        )
        if (lines.isEmpty()) return Result.retry()
        RadarNotifications.show(applicationContext, DAILY_ID, tr("Tu resumen de hoy"), lines.joinToString("\n"))
        return Result.success()
    }

    private companion object {
        const val DAILY_ID = 100
    }
}
