package com.dremarc.zafiro.system

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Guarda en memoria las últimas notificaciones en [NotificationStore]. Nunca las registra ni las persiste. */
class ZafiroNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        NotificationStore.setConnected(true)
        runCatching { activeNotifications?.sortedBy { it.postTime }?.forEach(::store) }
    }

    override fun onListenerDisconnected() = NotificationStore.setConnected(false)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) store(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null) NotificationStore.buffer.remove(sbn.key)
    }

    private fun store(sbn: StatusBarNotification) {
        val n = sbn.notification
        val sensitive = SensitiveAppsStore.get(this)
        val accepted = NotificationFilter.accept(
            packageName = sbn.packageName,
            ownPackage = packageName,
            ongoing = sbn.isOngoing || (n.flags and Notification.FLAG_ONGOING_EVENT) != 0,
            groupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            category = n.category,
            sensitive = sensitive.list.value,
            sensitiveSeeded = sensitive.seeded.value,
        )
        if (!accepted) return
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        NotificationStore.buffer.add(sbn.key, NotificationInfo(appLabel(sbn.packageName), title, text, sbn.postTime, sbn.packageName, n.category))
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        pkg
    }
}
