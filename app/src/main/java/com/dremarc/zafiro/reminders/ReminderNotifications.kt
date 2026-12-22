package com.dremarc.zafiro.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dremarc.zafiro.i18n.tr

object ReminderNotifications {
    const val CHANNEL_REMINDERS = "pending_reminders"
    const val CHANNEL_BRIEFING = "pending_briefing"
    const val CHANNEL_SPEAKING = "pending_speaking"
    const val ACTION_DONE = "com.dremarc.zafiro.reminders.DONE"
    const val ACTION_SNOOZE = "com.dremarc.zafiro.reminders.SNOOZE"
    const val EXTRA_ID = "task_id"
    private const val BRIEFING_ID = 4100
    private const val NUDGE_ID = 4101

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, tr("Recordatorios"), NotificationManager.IMPORTANCE_HIGH),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_BRIEFING, tr("Resumen diario"), NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SPEAKING, tr("Avisos hablados"), NotificationManager.IMPORTANCE_LOW),
        )
    }

    fun delivery(context: Context): DeliveryChannel {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channelOn = manager.getNotificationChannel(CHANNEL_REMINDERS)?.importance != NotificationManager.IMPORTANCE_NONE
        return DeliveryChannel(NotificationManagerCompat.from(context).areNotificationsEnabled(), channelOn)
    }

    fun showReminder(context: Context, task: PendingTask, offerListen: Boolean = false) {
        if (!delivery(context).available) return
        val builder = base(context, CHANNEL_REMINDERS)
            .setContentTitle(tr("Recordatorio"))
            .setContentText(task.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(task.title))
            .addAction(0, tr("Hecho"), action(context, ACTION_DONE, task.id))
            .addAction(0, tr("Posponer 10 min"), action(context, ACTION_SNOOZE, task.id))
        if (offerListen) {
            val text = SpokenBriefing.reminders(listOf(task))
            builder.addAction(0, tr("Escuchar"), SpokenAlertService.listenIntent(context, text, task.id.hashCode()))
        }
        context.getSystemService(NotificationManager::class.java).notify(task.id.hashCode(), builder.build())
    }

    fun showBriefing(context: Context, text: String, offerListen: Boolean = false) {
        if (!delivery(context).available) return
        val builder = base(context, CHANNEL_BRIEFING)
            .setContentTitle(tr("Tus pendientes de hoy"))
            .setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        if (offerListen) builder.addAction(0, tr("Escuchar"), SpokenAlertService.listenIntent(context, text, BRIEFING_ID))
        context.getSystemService(NotificationManager::class.java).notify(BRIEFING_ID, builder.build())
    }

    /** Aviso propio de Zafiro (evento pronto, pendientes vencidos), con su propio número. */
    fun showNudge(context: Context, text: String, offerListen: Boolean = false) {
        if (!delivery(context).available) return
        val builder = base(context, CHANNEL_BRIEFING)
            .setContentTitle(tr("Zafiro"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        if (offerListen) builder.addAction(0, tr("Escuchar"), SpokenAlertService.listenIntent(context, text, NUDGE_ID))
        context.getSystemService(NotificationManager::class.java).notify(NUDGE_ID, builder.build())
    }

    fun cancel(context: Context, taskId: String) {
        context.getSystemService(NotificationManager::class.java).cancel(taskId.hashCode())
    }

    private fun base(context: Context, channel: String): NotificationCompat.Builder {
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
    }

    private fun action(context: Context, action: String, id: String): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java)
            .setAction(action)
            .setData(Uri.fromParts("zafiro-reminder", id, null))
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context,
            id.hashCode() * 31 + action.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
