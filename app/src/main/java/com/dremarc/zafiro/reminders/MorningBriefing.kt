package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.i18n.tr
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Un evento del calendario para el resumen. */
data class BriefingEvent(val title: String, val begin: Long, val end: Long, val allDay: Boolean = false)

/** Lo que el resumen añade a los pendientes: agenda de hoy y clima, si los hay. */
data class BriefingExtras(val events: List<BriefingEvent> = emptyList(), val weather: String? = null)

/**
 * Resumen de la mañana: saludo, clima, agenda de hoy y pendientes.
 * Devuelve null si no hay nada que contar, para no avisar por avisar.
 */
object MorningBriefing {
    private const val MAX_EVENTS = 5

    fun build(tasks: List<PendingTask>, now: Long, zone: ZoneId, extras: BriefingExtras = BriefingExtras()): String? {
        val events = today(extras.events, now, zone)
        val taskPart = DailyBriefing.tasksOnly(tasks, now, zone)
        val weather = extras.weather?.trim()?.takeIf { it.isNotEmpty() }
        if (taskPart == null && events.isEmpty()) return null
        val out = StringBuilder(tr("Buenos días."))
        weather?.let { out.append('\n').append(tr("Clima: {0}", it)) }
        if (events.isNotEmpty()) {
            out.append('\n').append(tr("En tu agenda hoy:"))
            events.take(MAX_EVENTS).forEach { event ->
                val line = if (event.allDay) tr("- {0} (todo el día)", event.title)
                else tr("- {0} a las {1}", event.title, ReminderFormat.time(event.begin, zone))
                out.append('\n').append(line)
            }
            if (events.size > MAX_EVENTS) out.append('\n').append(tr("y {0} más.", events.size - MAX_EVENTS))
        }
        out.append('\n').append(taskPart ?: tr("No tienes pendientes."))
        return out.toString()
    }

    /** Eventos de hoy que aún no terminaron, en orden. */
    fun today(events: List<BriefingEvent>, now: Long, zone: ZoneId): List<BriefingEvent> {
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return events
            .filter { event ->
                when {
                    event.title.isBlank() -> false
                    // El calendario guarda los eventos de todo el día en medianoche UTC.
                    event.allDay -> {
                        val first = Instant.ofEpochMilli(event.begin).atZone(ZoneOffset.UTC).toLocalDate()
                        val last = Instant.ofEpochMilli(event.end).atZone(ZoneOffset.UTC).toLocalDate()
                        !day.isBefore(first) && (day.isBefore(last) || first == last && day == first)
                    }
                    else -> event.begin < end && event.end > start && event.end > now
                }
            }
            .sortedWith(compareByDescending<BriefingEvent> { it.allDay }.thenBy { it.begin })
    }
}
