package com.dremarc.zafiro.phonecontext

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.CalendarContract
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.data.radar.RadarData
import com.dremarc.zafiro.memory.MemoryService
import com.dremarc.zafiro.memory.MemorySource
import com.dremarc.zafiro.memory.MemoryStatus
import com.dremarc.zafiro.voice.VoicePersona
import com.dremarc.zafiro.reminders.ReminderService
import com.dremarc.zafiro.system.NotificationInfo
import com.dremarc.zafiro.system.NotificationStore
import com.dremarc.zafiro.system.SensitiveAppsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** Lee del teléfono solo lo que está encendido y la petición necesita. Nada se guarda ni se registra. */
class AndroidPhoneContext(
    context: Context,
    private val settings: ContextSettingsStore,
    private val reminders: ReminderService,
    private val radar: () -> RadarData,
    private val memory: MemoryService,
) : PhoneContextSource {
    private val app = context.applicationContext

    override suspend fun snapshot(request: String, previous: String, toolsActive: Boolean): PhoneSnapshot =
        withContext(Dispatchers.IO) {
            val current = settings.load()
            val topics = ContextRelevance.topics(request, previous)
            val zone = ZoneId.systemDefault()
            val now = System.currentTimeMillis()
            val data = PhoneData(
                tasks = if (Topic.TASKS in topics) read(emptyList()) { reminders.all() } else emptyList(),
                radarReminders = if (Topic.TASKS in topics) read(emptyList()) { radar().reminders } else emptyList(),
                events = if (Topic.CALENDAR in topics && current.calendar && !toolsActive) read(null) { events(now, zone) } else null,
                notifications = if (Topic.NOTIFICATIONS in topics && current.notifications && !toolsActive) notifications() else null,
                memories = if (Topic.MEMORY in topics && current.memory) {
                    try {
                        if (memory.enabled()) memory.list() else emptyList()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList()
                    }
                } else emptyList(),
                battery = if (Topic.BATTERY in topics && current.battery) read(null) { battery() } else null,
            )
            val sms = read("") { Telephony.Sms.getDefaultSmsPackage(app).orEmpty() }
            PhoneSnapshotBuilder.build(topics, current, data, now, zone, toolsActive, sms)
        }

    override suspend fun pendingAnswer(): String = withContext(Dispatchers.IO) {
        val data = radar()
        PendingAnswer.build(reminders.all(), data.reminders, data.items.size, System.currentTimeMillis(), ZoneId.systemDefault())
    }

    @Volatile private var cachedName: Pair<Long, String?>? = null

    /** Se consulta como mucho cada pocos minutos: es para la voz, no hace falta más. */
    override suspend fun userName(): String? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cachedName?.let { (at, name) -> if (now - at < NAME_TTL_MS) return@withContext name }
        val name = try {
            if (settings.load().memory && memory.enabled()) {
                VoicePersona.userName(memory.list().filter { it.source == MemorySource.USER && it.status == MemoryStatus.ACTIVE }.map { it.text })
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        cachedName = now to name
        name
    }

    private inline fun <T> read(fallback: T, block: () -> T): T = runCatching(block).getOrDefault(fallback)

    private fun notifications(): List<NotificationInfo>? =
        if (NotificationStore.isConnected.value) {
            val sensitive = SensitiveAppsStore.get(app)
            NotificationStore.buffer.snapshot().filterNot { sensitive.shouldIgnoreNotification(it.packageName) }
        } else null

    private fun battery(): BatteryInfo? {
        val intent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return BatteryInfo(level * 100 / scale, intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    internal fun events(now: Long, zone: ZoneId): List<CalendarEntry>? {
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(DAYS_AHEAD).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, start)
            ContentUris.appendId(it, end)
        }.build()
        val columns = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        return app.contentResolver.query(uri, columns, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { cursor ->
            buildList {
                while (cursor.moveToNext() && size < MAX_READ) {
                    val entry = CalendarEntry(cursor.getString(0).orEmpty(), cursor.getLong(1), cursor.getLong(2), cursor.getInt(3) != 0)
                    if (entry.end > now && entry.title.isNotBlank()) add(entry)
                }
            }
        }
    }

    private companion object {
        const val DAYS_AHEAD = 7L
        const val NAME_TTL_MS = 5 * 60_000L
        const val MAX_READ = 30
    }
}
