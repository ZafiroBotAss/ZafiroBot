package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.phonecontext.CalendarEntry
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Lo que el teléfono dice en este momento sobre el silencio. */
data class DeviceQuiet(
    val doNotDisturb: Boolean = false,
    val ringerSilent: Boolean = false,
    val inCall: Boolean = false,
)

enum class SpeakDecision {
    SPEAK,
    OFF,
    QUIET_HOURS,
    DO_NOT_DISTURB,
    RINGER_SILENT,
    IN_CALL,
}

/**
 * Decide si un aviso se dice en voz alta o solo se deja la notificación.
 * Ante la duda, calla: un aviso callado se puede escuchar luego con el botón de la notificación.
 */
object SpeakPolicy {
    fun decide(config: ReminderConfig, device: DeviceQuiet, now: LocalTime): SpeakDecision = when {
        !config.speakAloud -> SpeakDecision.OFF
        device.inCall -> SpeakDecision.IN_CALL
        config.quiet.contains(now) -> SpeakDecision.QUIET_HOURS
        device.doNotDisturb -> SpeakDecision.DO_NOT_DISTURB
        device.ringerSilent -> SpeakDecision.RINGER_SILENT
        else -> SpeakDecision.SPEAK
    }

    /** Cuando la persona pulsa «Escuchar» ella misma, solo una llamada lo impide. */
    fun decideOnRequest(device: DeviceQuiet): SpeakDecision =
        if (device.inCall) SpeakDecision.IN_CALL else SpeakDecision.SPEAK
}

object SpokenBriefing {
    private const val MAX_EVENTS = 5

    /** Agenda de hoy (solo lo que aún no terminó) para añadir al resumen de la mañana. */
    fun agenda(events: List<CalendarEntry>, now: Long, zone: ZoneId): String {
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val today = events
            .filter { it.title.isNotBlank() && it.begin < end && it.end > maxOf(start, now) }
            .sortedWith(compareBy<CalendarEntry> { !it.allDay }.thenBy { it.begin })
        if (today.isEmpty()) return ""
        val out = StringBuilder('\n' + tr("Agenda de hoy:"))
        today.take(MAX_EVENTS).forEach { event ->
            out.append('\n')
            if (event.allDay) out.append(tr("- {0} (todo el día)", event.title))
            else out.append(tr("- {0} a las {1}", event.title, ReminderFormat.time(maxOf(event.begin, start), zone)))
        }
        if (today.size > MAX_EVENTS) out.append('\n').append(tr("y {0} más.", today.size - MAX_EVENTS))
        return out.toString()
    }

    /** Texto de uno o varios recordatorios que vencen a la vez. */
    fun reminders(tasks: List<PendingTask>): String = when (tasks.size) {
        0 -> ""
        1 -> tr("Recordatorio: {0}.", tasks.first().title)
        else -> tr("Tienes {0} recordatorios: {1}.", tasks.size, tasks.joinToString(", ") { it.title })
    }

    /** Convierte el texto de la notificación en frases para leer: sin guiones ni saltos de línea. */
    fun forSpeech(text: String): String =
        text.lineSequence()
            .map { it.trim().removePrefix("-").trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ") { line ->
                if (line.last() in ".:!?,;") line else "$line."
            }
}
