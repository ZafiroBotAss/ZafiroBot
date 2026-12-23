package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.phonecontext.CalendarEntry
import java.time.Instant
import java.time.ZoneId

enum class NudgeKind { EVENT_SOON, OVERDUE }

/** Un aviso propio de Zafiro. [key] evita repetirlo; se guarda con la hora en que se dio. */
data class Nudge(val kind: NudgeKind, val text: String, val key: String)

/**
 * Decide cuándo Zafiro avisa sin que se lo pidan: un evento que empieza pronto o pendientes vencidos.
 * Apagado por defecto y por tipo; nunca en horas de silencio; cada tipo espera su tiempo para no insistir.
 * Solo avisa: no hace nada en el teléfono. Sin Android para probarlo.
 */
object ProactivePolicy {
    const val OVERDUE_KEY = "overdue"
    const val OVERDUE_COOLDOWN_MS = 4 * 3_600_000L
    const val OVERDUE_GRACE_MS = 3_600_000L
    const val EVENT_GAP_MS = 10 * 60_000L
    const val RECHECK_MS = 3 * 3_600_000L
    const val MIN_DELAY_MS = 60_000L

    fun decide(
        now: Long,
        zone: ZoneId,
        config: ReminderConfig,
        events: List<CalendarEntry>,
        tasks: List<PendingTask>,
        last: Map<String, Long>,
    ): Nudge? {
        if (config.quiet.contains(Instant.ofEpochMilli(now).atZone(zone).toLocalTime())) return null
        if (config.nudgeEvents) eventSoon(now, config, events, last)?.let { return it }
        if (config.nudgeOverdue) overdue(now, tasks, last)?.let { return it }
        return null
    }

    private fun eventSoon(now: Long, config: ReminderConfig, events: List<CalendarEntry>, last: Map<String, Long>): Nudge? {
        val lastEvent = last.filterKeys { it.startsWith(EVENT_PREFIX) }.values.maxOrNull() ?: 0L
        if (now - lastEvent < EVENT_GAP_MS) return null
        val lead = config.nudgeLeadMinutes.coerceIn(5, 120) * 60_000L
        val event = events
            .filter { !it.allDay && it.title.isNotBlank() && it.begin > now && it.begin - now <= lead + SLACK_MS }
            .filter { eventKey(it) !in last }
            .minByOrNull { it.begin } ?: return null
        val minutes = ((event.begin - now + 30_000L) / 60_000L).coerceAtLeast(1)
        return Nudge(NudgeKind.EVENT_SOON, tr("«{0}» empieza en {1} minutos.", event.title, minutes), eventKey(event))
    }

    private fun overdue(now: Long, tasks: List<PendingTask>, last: Map<String, Long>): Nudge? {
        val previous = last[OVERDUE_KEY] ?: 0L
        if (now - previous < OVERDUE_COOLDOWN_MS) return null
        val late = overdueTasks(now, tasks)
        val text = when (late.size) {
            0 -> return null
            1 -> tr("Tienes un pendiente vencido: {0}.", late.first().title)
            else -> tr("Tienes {0} pendientes vencidos.", late.size)
        }
        return Nudge(NudgeKind.OVERDUE, text, OVERDUE_KEY)
    }

    fun overdueTasks(now: Long, tasks: List<PendingTask>): List<PendingTask> =
        tasks.filter { it.isActive && it.dueAt != null && it.dueAt < now - OVERDUE_GRACE_MS }

    /** Próxima vez que vale la pena mirar, o null si no hay nada encendido. */
    fun nextCheck(
        now: Long,
        config: ReminderConfig,
        events: List<CalendarEntry>,
        tasks: List<PendingTask>,
        last: Map<String, Long>,
        deliveryAvailable: Boolean = true,
    ): Long? {
        if (!config.nudgeEvents && !config.nudgeOverdue) return null
        var next = now + RECHECK_MS
        if (config.nudgeEvents) {
            val lead = config.nudgeLeadMinutes.coerceIn(5, 120) * 60_000L
            val gapEnds = (last.filterKeys { it.startsWith(EVENT_PREFIX) }.values.maxOrNull() ?: 0L) + EVENT_GAP_MS
            events.filter { !it.allDay && it.title.isNotBlank() && it.begin > now && eventKey(it) !in last }
                .forEach { next = minOf(next, maxOf(it.begin - lead, gapEnds)) }
        }
        if (config.nudgeOverdue && overdueTasks(now, tasks).isNotEmpty()) {
            next = minOf(next, (last[OVERDUE_KEY] ?: 0L) + OVERDUE_COOLDOWN_MS)
        }
        val floor = if (deliveryAvailable) MIN_DELAY_MS else ReminderPlanner.RETRY_NO_CHANNEL_MILLIS
        return maxOf(next, now + floor)
    }

    /** Desde cuándo y hasta cuándo se leen eventos: las próximas 24 h, no solo lo que queda de hoy. */
    fun eventWindow(now: Long): Pair<Long, Long> = now to now + KEEP_MS

    /** Solo se guardan las claves del último día: la lista no crece. */
    fun prune(last: Map<String, Long>, now: Long): Map<String, Long> =
        last.filterValues { now - it < KEEP_MS }

    fun eventKey(event: CalendarEntry): String = EVENT_PREFIX + event.begin + ":" + event.title.hashCode()

    private const val EVENT_PREFIX = "event:"
    private const val SLACK_MS = 2 * 60_000L
    private const val KEEP_MS = 24 * 3_600_000L
}
