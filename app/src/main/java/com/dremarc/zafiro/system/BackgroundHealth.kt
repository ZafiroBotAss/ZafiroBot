package com.dremarc.zafiro.system

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.dremarc.zafiro.i18n.tr

/** Lo que Zafiro puede comprobar de verdad sobre su vida en segundo plano. */
data class BackgroundChecks(
    val batteryUnrestricted: Boolean,
    val exactAlarms: Boolean,
    val notifications: Boolean,
    val accessibility: Boolean,
    val assistant: Boolean,
    val xiaomi: Boolean,
)

/** Pantallas del sistema que la tarjeta puede abrir. */
enum class BackgroundFix { NOTIFICATIONS, BATTERY, AUTOSTART, EXACT_ALARMS, ACCESSIBILITY, ASSISTANT }

object BackgroundHealth {
    const val WAKE = "wake_ran"
    const val ALERT = "alert_ran"

    /** Ajustes que faltan, en orden de importancia. El Inicio automático de Xiaomi no se puede leer: siempre se ofrece. */
    fun pending(c: BackgroundChecks): List<BackgroundFix> = buildList {
        if (!c.notifications) add(BackgroundFix.NOTIFICATIONS)
        if (!c.batteryUnrestricted) add(BackgroundFix.BATTERY)
        if (c.xiaomi) add(BackgroundFix.AUTOSTART)
        if (!c.exactAlarms) add(BackgroundFix.EXACT_ALARMS)
        if (!c.accessibility) add(BackgroundFix.ACCESSIBILITY)
        if (!c.assistant) add(BackgroundFix.ASSISTANT)
    }

    fun isXiaomi(manufacturer: String?, brand: String?): Boolean =
        listOf(manufacturer, brand).any { it != null && XIAOMI.any { name -> it.equals(name, ignoreCase = true) } }

    /** «hace 5 min», «nunca»… Solo cuenta lo que se guardó al ocurrir. */
    fun ago(last: Long, now: Long): String {
        if (last <= 0L) return tr("nunca")
        val minutes = ((now - last).coerceAtLeast(0L)) / 60_000L
        return when {
            minutes < 1 -> tr("hace menos de un minuto")
            minutes < 60 -> tr("hace {0} min", minutes)
            minutes < 48 * 60 -> tr("hace {0} h", minutes / 60)
            else -> tr("hace {0} días", minutes / (24 * 60))
        }
    }

    /** Para no escribir en disco a cada momento: como mucho una vez cada [MIN_GAP_MS]. */
    fun shouldRecord(previous: Long, now: Long): Boolean =
        previous <= 0L || now < previous || now - previous >= MIN_GAP_MS

    const val MIN_GAP_MS = 10 * 60_000L
    private val XIAOMI = listOf("xiaomi", "redmi", "poco")
}

/** Última vez que algo corrió de verdad. Se guarda en el teléfono y nunca sale de él. */
object Heartbeat {
    private const val PREFS = "health"
    private val cache = HashMap<String, Long>(4)

    fun mark(context: Context, key: String, now: Long = System.currentTimeMillis()) {
        val previous = synchronized(cache) { cache[key] } ?: prefs(context).getLong(key, 0L)
        if (!BackgroundHealth.shouldRecord(previous, now)) return
        synchronized(cache) { cache[key] = now }
        prefs(context).edit().putLong(key, now).apply()
    }

    fun last(context: Context, key: String): Long = prefs(context).getLong(key, 0L)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Lecturas y accesos del teléfono para la tarjeta. Sin pruebas unitarias: depende de Android. */
object BackgroundSystem {
    fun accessibilityOn(context: Context): Boolean {
        val list = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        val id = "${context.packageName}/${ZafiroAccessibilityService::class.java.name}"
        return list.split(':').any { it.equals(id, ignoreCase = true) }
    }

    fun read(context: Context): BackgroundChecks {
        val power = context.getSystemService(PowerManager::class.java)
        val alarms = context.getSystemService(AlarmManager::class.java)
        return BackgroundChecks(
            batteryUnrestricted = power?.isIgnoringBatteryOptimizations(context.packageName) == true,
            exactAlarms = Build.VERSION.SDK_INT < 31 || alarms?.canScheduleExactAlarms() == true,
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            accessibility = accessibilityOn(context),
            assistant = QuickAccess.isAssistant(context),
            xiaomi = BackgroundHealth.isXiaomi(Build.MANUFACTURER, Build.BRAND),
        )
    }

    /** Abre la pantalla de [fix]; si el teléfono no la tiene, la ficha de la app. */
    fun open(context: Context, fix: BackgroundFix) {
        val pkg = context.packageName
        val packageUri = Uri.parse("package:$pkg")
        val candidates = when (fix) {
            BackgroundFix.NOTIFICATIONS -> listOf(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            )
            BackgroundFix.BATTERY -> listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
            BackgroundFix.AUTOSTART -> listOf(
                Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            )
            BackgroundFix.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= 31) {
                listOf(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
            } else {
                emptyList()
            }
            BackgroundFix.ACCESSIBILITY -> listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            BackgroundFix.ASSISTANT -> listOf(
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            )
        } + Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        for (intent in candidates) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
    }
}
