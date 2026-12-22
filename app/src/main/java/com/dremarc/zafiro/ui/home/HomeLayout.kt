package com.dremarc.zafiro.ui.home

import androidx.compose.runtime.Immutable
import com.dremarc.zafiro.reminders.PendingTask
import java.time.Instant
import java.time.ZoneId

internal enum class HomeBlock { TALK, WRITE, TODAY, IDEAS, MORE }

internal val HomePrimaryBlocks: List<HomeBlock> = HomeBlock.entries.toList()

internal const val MAX_HOME_PRIMARY = 5

internal enum class HomeTool { RADAR, WHATSAPP, USAGE, TERMINAL }

internal const val QUICK_IDEAS = 2

internal fun quickIdeas(all: List<String>): List<String> = all.take(QUICK_IDEAS)

internal fun moreIdeas(all: List<String>): List<String> = all.drop(QUICK_IDEAS)

@Immutable
data class TodaySummary(val count: Int, val next: String?, val undated: Int)

internal fun todaySummary(tasks: List<PendingTask>, now: Long, zone: ZoneId): TodaySummary {
    val open = tasks.filter { it.isActive }
    val endOfToday = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val today = open.filter { it.dueAt != null && it.dueAt < endOfToday }.sortedBy { it.dueAt }
    return TodaySummary(count = today.size, next = today.firstOrNull()?.title, undated = open.count { it.dueAt == null })
}
