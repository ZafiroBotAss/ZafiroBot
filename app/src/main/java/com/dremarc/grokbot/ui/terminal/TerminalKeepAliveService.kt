package com.dremarc.grokbot.ui.terminal

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Foreground service mínimo: mantiene vivo el proceso mientras hay un shell corriendo
 * y la app está en segundo plano. No hace trabajo propio.
 */
class TerminalKeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Terminal", NotificationManager.IMPORTANCE_LOW),
            )
        val openApp = packageManager.getLaunchIntentForPackage(packageName)
            ?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("Terminal activa")
            .setContentText("Linux sigue ejecutándose en segundo plano")
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    companion object {
        const val ACTION_STOP = "stop"
        private const val CHANNEL_ID = "terminal"
        private const val NOTIFICATION_ID = 1
    }
}
