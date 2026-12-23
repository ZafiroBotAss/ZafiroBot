package com.dremarc.zafiro.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ReminderPlanner {
    // Nombres de los trabajos de WorkManager de la 1.24; ahora se usan alarmas exactas y se borran.
    private const val TICK = "pending-reminder-tick"
    private const val BRIEFING = "pending-reminder-briefing"
    const val RETRY_NO_CHANNEL_MILLIS = 15 * 60_000L
    const val BACKLOG_GAP_MILLIS = 5_000L

    fun schedule(context: Context) {
        scheduleTick(context)
        scheduleBriefing(context)
        scheduleProactive(context)
    }

    /** Próxima revisión de avisos propios; sin alarma si están apagados. */
    fun scheduleProactive(context: Context) {
        // Lee el calendario: nunca en el hilo principal (arranque de la app, cambios desde la pantalla).
        if (Looper.myLooper() == Looper.getMainLooper()) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch { scheduleProactive(app) }
            return
        }
        val service = ReminderRuntime.get(context)
        val config = service.config()
        val now = System.currentTimeMillis()
        val events = if (config.nudgeEvents || config.nudgeTomorrow) DeviceReader.upcomingEvents(context, now) else emptyList()
        val next = ProactivePolicy.nextCheck(
            now, config, events, service.all(), ProactiveState.load(context, now), service.deliveryAvailable(),
        )
        ReminderAlarms.set(context, ReminderAlarms.ACTION_PROACTIVE, next?.let(service::deferForQuiet))
    }

    fun scheduleTick(context: Context, minDelayMillis: Long = 0) {
        WorkManager.getInstance(context).cancelUniqueWork(TICK)
        ReminderAlarms.set(context, ReminderAlarms.ACTION_TICK, ReminderRuntime.get(context).nextWakeAt(minDelayMillis))
    }

    fun scheduleBriefing(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(BRIEFING)
        ReminderAlarms.set(context, ReminderAlarms.ACTION_BRIEFING, ReminderRuntime.get(context).nextBriefingAt())
    }
}

/** Solo para trabajos que quedaron en cola desde la 1.24: hacen lo mismo que la alarma. */
class ReminderTickWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ReminderAlerts.tick(applicationContext)
        return Result.success()
    }
}

/** Solo para trabajos que quedaron en cola desde la 1.24: hacen lo mismo que la alarma. */
class BriefingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ReminderAlerts.briefing(applicationContext)
        return Result.success()
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(ReminderNotifications.EXTRA_ID) ?: return
        val action = intent.action ?: return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val service = ReminderRuntime.get(app)
                when (action) {
                    ReminderNotifications.ACTION_DONE -> service.dismissFired(id)
                    ReminderNotifications.ACTION_SNOOZE -> service.snooze(id)
                }
                ReminderNotifications.cancel(app, id)
            } finally {
                pending.finish()
            }
        }
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderPlanner.schedule(app)
            } finally {
                pending.finish()
            }
        }
    }
}
