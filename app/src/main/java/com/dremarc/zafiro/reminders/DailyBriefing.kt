package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.i18n.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReminderFormat {
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")
    private val DATE = DateTimeFormatter.ofPattern("dd/MM")
    private val DATE_TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm")

    fun time(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).format(TIME)

    fun date(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).format(DATE)

    fun dateTime(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).format(DATE_TIME)
}

object DailyBriefing {
    private const val MAX_PER_SECTION = 5

    fun build(tasks: List<PendingTask>, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val groups = group(tasks, now, zone)
        val total = groups.total
        val header = when (total) {
            0 -> return tr("Buenos días. No tienes pendientes.")
            1 -> tr("Buenos días. Tienes 1 pendiente.")
            else -> tr("Buenos días. Tienes {0} pendientes.", total)
        }
        return header + sections(groups, zone)
    }

    fun summary(tasks: List<PendingTask>, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val groups = group(tasks, now, zone)
        // El resumen que se pide a mano también cuenta lo de los próximos días.
        val listed = (groups.overdue + groups.today + groups.undated).mapTo(HashSet()) { it.id }
        val later = tasks.filter { it.isActive && it.id !in listed }.sortedBy { it.dueAt }
        val total = groups.total + later.size
        val header = when (total) {
            0 -> return tr("No tienes pendientes.")
            1 -> tr("Tienes 1 pendiente.")
            else -> tr("Tienes {0} pendientes.", total)
        }
        val upcoming = StringBuilder()
        section(upcoming, tr("Próximos:"), later) { "- ${it.title} (${ReminderFormat.dateTime(it.dueAt!!, zone)})" }
        return header + sections(groups, zone) + upcoming
    }

    /** Solo la parte de pendientes ("Tienes 2 pendientes." y sus listas), o null si no hay. */
    fun tasksOnly(tasks: List<PendingTask>, now: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        val groups = group(tasks, now, zone)
        val header = when (groups.total) {
            0 -> return null
            1 -> tr("Tienes 1 pendiente.")
            else -> tr("Tienes {0} pendientes.", groups.total)
        }
        return header + sections(groups, zone)
    }

    private class Groups(val overdue: List<PendingTask>, val today: List<PendingTask>, val undated: List<PendingTask>) {
        val total: Int get() = overdue.size + today.size + undated.size
    }

    private fun group(tasks: List<PendingTask>, now: Long, zone: ZoneId): Groups {
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val active = tasks.filter { it.isActive }
        val overdue = active.filter { it.dueAt != null && it.dueAt < start }.sortedBy { it.dueAt }
        val today = active.filter { it.dueAt != null && it.dueAt in start until end }.sortedBy { it.dueAt }
        val undated = active.filter { it.dueAt == null }.sortedBy { it.createdAt }
        return Groups(overdue, today, undated)
    }

    private fun sections(groups: Groups, zone: ZoneId): String {
        val out = StringBuilder()
        section(out, tr("Vencidos:"), groups.overdue) { tr("- {0} (desde el {1})", it.title, ReminderFormat.date(it.dueAt!!, zone)) }
        section(out, tr("Para hoy:"), groups.today) { tr("- {0} a las {1}", it.title, ReminderFormat.time(it.dueAt!!, zone)) }
        section(out, tr("Sin fecha:"), groups.undated) { "- ${it.title}" }
        return out.toString()
    }

    private fun section(out: StringBuilder, title: String, items: List<PendingTask>, line: (PendingTask) -> String) {
        if (items.isEmpty()) return
        out.append('\n').append(title)
        items.take(MAX_PER_SECTION).forEach { out.append('\n').append(line(it)) }
        if (items.size > MAX_PER_SECTION) out.append('\n').append(tr("y {0} más.", items.size - MAX_PER_SECTION))
    }
}
