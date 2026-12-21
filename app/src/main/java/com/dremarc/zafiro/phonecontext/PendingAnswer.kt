package com.dremarc.zafiro.phonecontext

import com.dremarc.zafiro.data.radar.Reminder
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.reminders.DailyBriefing
import com.dremarc.zafiro.reminders.PendingTask
import com.dremarc.zafiro.reminders.ReminderFormat
import java.time.ZoneId

/** Pendientes de Zafiro y recordatorios del Radar en un solo texto. */
object PendingAnswer {
    private const val MAX_RADAR = 5

    fun build(tasks: List<PendingTask>, radar: List<Reminder>, detected: Int, now: Long, zone: ZoneId): String {
        val parts = ArrayList<String>()
        if (tasks.any { it.isActive } || radar.isEmpty()) parts += DailyBriefing.summary(tasks, now, zone)
        if (radar.isNotEmpty()) {
            val shown = radar.sortedBy { it.at }.take(MAX_RADAR)
                .joinToString("\n") { "- ${it.text} (${ReminderFormat.dateTime(it.at, zone)})" }
            val more = if (radar.size > MAX_RADAR) "\n" + tr("y {0} más.", radar.size - MAX_RADAR) else ""
            parts += tr("Recordatorios del Radar:") + "\n" + shown + more
        }
        if (detected > 0) parts += tr("Además, el Radar detectó pendientes en tu correo o calendario: {0}. Míralos en Radar.", detected)
        return parts.joinToString("\n")
    }
}
