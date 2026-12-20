package com.dremarc.zafiro.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object ReminderPlanner {
    private const val TICK = "pending-reminder-tick"
    private const val BRIEFING = "pending-reminder-briefing"
    const val RETRY_NO_CHANNEL_MILLIS = 15 * 60_000L
    const val BACKLOG_GAP_MILLIS = 5_000L

    fun schedule(context: Context) {
        scheduleTick(context)
        scheduleBriefing(context)
    }

    fun scheduleTick(context: Context, minDelayMillis: Long = 0) {
        val manager = WorkManager.getInstance(context)
        val wake = ReminderRuntime.get(context).nextWakeAt(minDelayMillis)
        if (wake == null) {
            manager.cancelUniqueWork(TICK)
            return
        }
        val delay = (wake - System.currentTimeMillis()).coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<ReminderTickWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        manager.enqueueUniqueWork(TICK, ExistingWorkPolicy.REPLACE, request)
    }

    fun scheduleBriefing(context: Context) {
        val manager = WorkManager.getInstance(context)
        val at = ReminderRuntime.get(context).nextBriefingAt()
        if (at == null) {
            manager.cancelUniqueWork(BRIEFING)
            return
        }
        val delay = (at - System.currentTimeMillis()).coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<BriefingWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        manager.enqueueUniqueWork(BRIEFING, ExistingWorkPolicy.REPLACE, request)
    }
}

class ReminderTickWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val service = ReminderRuntime.get(applicationContext)
        if (!service.deliveryAvailable()) {
            ReminderPlanner.scheduleTick(applicationContext, ReminderPlanner.RETRY_NO_CHANNEL_MILLIS)
            return Result.success()
        }
        val fired = service.fireDue()
        fired.forEach { ReminderNotifications.showReminder(applicationContext, it) }
        ReminderPlanner.scheduleTick(
            applicationContext,
            if (fired.isEmpty()) 0 else ReminderPlanner.BACKLOG_GAP_MILLIS,
        )
        return Result.success()
    }
}

class BriefingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val service = ReminderRuntime.get(applicationContext)
        val text = service.briefingText()
        if (text != null) ReminderNotifications.showBriefing(applicationContext, text)
        ReminderPlanner.scheduleBriefing(applicationContext)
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
