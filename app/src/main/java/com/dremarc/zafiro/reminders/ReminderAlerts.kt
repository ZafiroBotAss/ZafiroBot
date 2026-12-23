package com.dremarc.zafiro.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.phonecontext.BatteryInfo
import com.dremarc.zafiro.phonecontext.CalendarEntry
import com.dremarc.zafiro.system.BackgroundHealth
import com.dremarc.zafiro.system.Heartbeat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Alarmas exactas para los recordatorios y el resumen de la mañana. WorkManager no da hora exacta
 * y HyperOS lo retrasa; AlarmManager con «allow while idle» suena aunque el teléfono esté en reposo.
 */
object ReminderAlarms {
    const val ACTION_TICK = "com.dremarc.zafiro.reminders.ALARM_TICK"
    const val ACTION_BRIEFING = "com.dremarc.zafiro.reminders.ALARM_BRIEFING"
    const val ACTION_PROACTIVE = "com.dremarc.zafiro.reminders.ALARM_PROACTIVE"

    /** Programa la alarma de [action] para [at], o la quita si [at] es null. */
    fun set(context: Context, action: String, at: Long?) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            Intent(context, ReminderAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.cancel(intent)
        if (at == null) return
        val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
        try {
            if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ReminderAlarms.ACTION_TICK -> ReminderAlerts.tick(app)
                    ReminderAlarms.ACTION_BRIEFING -> ReminderAlerts.briefing(app)
                    ReminderAlarms.ACTION_PROACTIVE -> ReminderAlerts.proactive(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Lo que pasa cuando suena una alarma: notificación siempre y voz solo si se puede. */
object ReminderAlerts {
    fun tick(context: Context) {
        Heartbeat.mark(context, BackgroundHealth.ALERT)
        val service = ReminderRuntime.get(context)
        if (!service.deliveryAvailable()) {
            ReminderPlanner.scheduleTick(context, ReminderPlanner.RETRY_NO_CHANNEL_MILLIS)
            return
        }
        val fired = service.fireDue()
        if (fired.isNotEmpty()) {
            val spoken = speakIfAllowed(context, service, SpokenBriefing.reminders(fired))
            fired.forEach { ReminderNotifications.showReminder(context, it, offerListen = !spoken) }
        }
        ReminderPlanner.scheduleTick(context, if (fired.isEmpty()) 0 else ReminderPlanner.BACKLOG_GAP_MILLIS)
    }

    fun briefing(context: Context) {
        Heartbeat.mark(context, BackgroundHealth.ALERT)
        val service = ReminderRuntime.get(context)
        val text = service.briefingText(DeviceReader.todayEvents(context))
        if (text != null && service.deliveryAvailable()) {
            val spoken = speakIfAllowed(context, service, text)
            ReminderNotifications.showBriefing(context, text, offerListen = !spoken)
        }
        ReminderPlanner.scheduleBriefing(context)
    }

    /** Aviso propio (evento pronto, pendientes vencidos) si está encendido; luego la próxima revisión. */
    fun proactive(context: Context) {
        val service = ReminderRuntime.get(context)
        val config = service.config()
        if (config.anyNudge) {
            val now = System.currentTimeMillis()
            val events = if (config.nudgeEvents || config.nudgeTomorrow) DeviceReader.upcomingEvents(context, now) else emptyList()
            val last = ProactiveState.load(context, now)
            val nudge = ProactivePolicy.decide(now, ZoneId.systemDefault(), config, events, service.all(), last, DeviceReader.battery(context))
            if (nudge != null && service.deliveryAvailable()) {
                val spoken = speakIfAllowed(context, service, nudge.text)
                ReminderNotifications.showNudge(context, nudge.text, offerListen = !spoken)
                ProactiveState.save(context, last + (nudge.key to now), now)
            }
        }
        ReminderPlanner.scheduleProactive(context)
    }

    private fun speakIfAllowed(context: Context, service: ReminderService, text: String): Boolean {
        if (text.isBlank()) return false
        if (service.speakDecision(DeviceReader.quiet(context)) != SpeakDecision.SPEAK) return false
        return SpokenAlertService.start(context, text, requested = false)
    }
}

/** Lecturas del teléfono que necesitan los avisos. No guardan nada. */
object DeviceReader {
    fun quiet(context: Context): DeviceQuiet {
        val notifications = context.getSystemService(NotificationManager::class.java)
        val audio = context.getSystemService(AudioManager::class.java)
        val filter = notifications?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        val mode = audio?.mode ?: AudioManager.MODE_NORMAL
        return DeviceQuiet(
            doNotDisturb = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
            ringerSilent = (audio?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL) != AudioManager.RINGER_MODE_NORMAL,
            inCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION ||
                mode == AudioManager.MODE_RINGTONE,
        )
    }

    fun battery(context: Context): BatteryInfo? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return BatteryInfo(level * 100 / scale, intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    /** Eventos de hoy del calendario, para el resumen de la mañana. */
    fun todayEvents(context: Context): List<CalendarEntry> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        return events(context, today.atStartOfDay(zone).toInstant().toEpochMilli(), today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
    }

    /** Eventos de las próximas 24 h, para avisar también de uno pasada la medianoche. */
    fun upcomingEvents(context: Context, now: Long): List<CalendarEntry> =
        ProactivePolicy.eventWindow(now).let { (from, to) -> events(context, from, to) }

    /** Solo si la persona dejó ver el calendario y dio el permiso. Lee el disco: fuera del hilo principal. */
    private fun events(context: Context, from: Long, to: Long): List<CalendarEntry> = runCatching {
        val app = context.applicationContext as? ZafiroApplication ?: return emptyList()
        if (!app.container.contextSettings.load().calendar) return emptyList()
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val columns = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        app.contentResolver.query(uri, columns, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { cursor ->
            buildList {
                while (cursor.moveToNext() && size < MAX_EVENTS) {
                    add(CalendarEntry(cursor.getString(0).orEmpty(), cursor.getLong(1), cursor.getLong(2), cursor.getInt(3) != 0))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    private const val MAX_EVENTS = 20
}

/** Cuándo se dio cada aviso propio. Solo en el teléfono y con las claves del último día. */
object ProactiveState {
    private const val PREFS = "proactive"

    fun load(context: Context, now: Long): Map<String, Long> {
        val all = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
        return ProactivePolicy.prune(all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap(), now)
    }

    fun save(context: Context, last: Map<String, Long>, now: Long) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear()
        ProactivePolicy.prune(last, now).forEach { (k, v) -> editor.putLong(k, v) }
        editor.apply()
    }
}
