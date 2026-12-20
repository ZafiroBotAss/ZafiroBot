package com.dremarc.zafiro.memory

import kotlin.math.ln
import kotlin.math.pow

data class DecayConfig(
    val halfLifeDays: Double = 60.0,
    val archiveBelow: Double = 0.15,
    val minAgeDays: Double = 14.0,
)

object MemoryDecay {
    fun retention(item: MemoryItem, now: Long, config: DecayConfig = DecayConfig()): Double {
        val reference = maxOf(item.lastUsedAt, item.createdAt)
        val ageDays = (now - reference).coerceAtLeast(0).toDouble() / MemoryScorer.DAY_MILLIS
        val strength = 1.0 + 2.0 * item.importance.coerceIn(0, 100) / 100.0 + ln(1.0 + item.useCount.coerceAtLeast(0))
        return 0.5.pow(ageDays / (config.halfLifeDays * strength))
    }

    fun toArchive(items: List<MemoryItem>, now: Long, config: DecayConfig = DecayConfig()): List<MemoryItem> =
        items
            .filter { it.status == MemoryStatus.ACTIVE && !it.pinned }
            .filter { (now - maxOf(it.lastUsedAt, it.createdAt)).toDouble() / MemoryScorer.DAY_MILLIS >= config.minAgeDays }
            .filter { retention(it, now, config) < config.archiveBelow }
            .map { it.copy(status = MemoryStatus.ARCHIVED) }
}
