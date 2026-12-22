package com.dremarc.zafiro.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

sealed interface NoticeDecision {
    data class Notify(val version: String, val key: String) : NoticeDecision
    data object Skip : NoticeDecision
}

object UpdateNotice {
    const val EXTRA_OPEN_UPDATE = "zafiro.open_update"

    fun decide(
        installedVersionCode: Long,
        installedVersionName: String,
        latest: ReleaseUpdate?,
        lastNotified: String?,
    ): NoticeDecision {
        if (latest == null || latest.versionCode <= installedVersionCode) return NoticeDecision.Skip
        val key = latest.versionCode.toString()
        if (key == lastNotified) return NoticeDecision.Skip
        val version = latest.title.takeIf { it.isNotBlank() } ?: key
        return NoticeDecision.Notify(version, key)
    }

    fun shouldSchedule(enabled: Boolean): Boolean = enabled
}

class UpdateNoticePrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("update_notice", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var lastNotified: String?
        get() = prefs.getString(KEY_LAST, null)
        set(value) = prefs.edit().putString(KEY_LAST, value).apply()

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_LAST = "last_notified"
    }
}

internal object UpdateNoticeScheduler {
    private const val WORK = "update-notice"

    fun apply(context: Context, enabled: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (!UpdateNotice.shouldSchedule(enabled)) {
            manager.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateNoticeWorker>(12, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

internal object UpdateNoticeNotifications {
    private const val CHANNEL = "updates"
    private const val NOTIFICATION_ID = 201

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Actualizaciones"), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun show(context: Context, version: String): Boolean {
        if (!canNotify(context)) return false
        createChannel(context)
        val intent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return false)
            .putExtra(UpdateNotice.EXTRA_OPEN_UPDATE, true)
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = tr("Versión {0} disponible. Toca para instalarla.", version)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(tr("Actualización nueva de Zafiro"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        return true
    }
}

class UpdateNoticeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as ZafiroApplication).container
        val prefs = UpdateNoticePrefs(applicationContext)
        if (!prefs.enabled) return Result.success()
        val latest = try {
            withContext(Dispatchers.IO) { container.updater.fetchLatest() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
        val decision = UpdateNotice.decide(
            container.updater.installedVersionCode,
            container.updater.versionName,
            latest,
            prefs.lastNotified,
        )
        if (decision is NoticeDecision.Notify && UpdateNoticeNotifications.show(applicationContext, decision.version)) {
            prefs.lastNotified = decision.key
        }
        return Result.success()
    }

    private companion object {
        const val MAX_RETRIES = 2
    }
}
