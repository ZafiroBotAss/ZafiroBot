package com.dremarc.zafiro.ui.home

import androidx.compose.runtime.Immutable
import com.dremarc.zafiro.reminders.PendingTask
import java.time.Instant
import java.time.ZoneId

/** Escribir ya no va aquí: la pestaña Chat lo hace. */
internal enum class HomeBlock { TALK, TODAY, IDEAS, MORE }

internal val HomePrimaryBlocks: List<HomeBlock> = HomeBlock.entries.toList()

internal const val MAX_HOME_PRIMARY = 5

/** Solo lo que no está en la barra inferior (Radar y Terminal ya tienen pestaña). */
internal enum class HomeTool { WHATSAPP, USAGE }

internal const val QUICK_IDEAS = 2

internal fun quickIdeas(all: List<String>): List<String> = all.take(QUICK_IDEAS)

internal fun moreIdeas(all: List<String>): List<String> = all.drop(QUICK_IDEAS)

/** [alerts] y [firstAlert] vienen de los pendientes que Radar encontró en Google. */
@Immutable
data class TodaySummary(
    val count: Int,
    val next: String?,
    val undated: Int,
    val alerts: Int = 0,
    val firstAlert: String? = null,
) {
    val isEmpty: Boolean get() = count == 0 && undated == 0 && alerts == 0
}

internal fun todaySummary(
    tasks: List<PendingTask>,
    now: Long,
    zone: ZoneId,
    radarAlerts: List<String> = emptyList(),
): TodaySummary {
    val open = tasks.filter { it.isActive }
    val endOfToday = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val today = open.filter { it.dueAt != null && it.dueAt < endOfToday }.sortedBy { it.dueAt }
    val alerts = radarAlerts.filter { it.isNotBlank() }
    return TodaySummary(
        count = today.size,
        next = today.firstOrNull()?.title,
        undated = open.count { it.dueAt == null },
        alerts = alerts.size,
        firstAlert = alerts.firstOrNull(),
    )
}
