package com.dremarc.zafiro.memory

import kotlin.math.ln
import kotlin.math.pow

data class ScoreWeights(
    val text: Double = 0.5,
    val recency: Double = 0.2,
    val importance: Double = 0.2,
    val usage: Double = 0.1,
)

class MemoryScorer(
    private val weights: ScoreWeights = ScoreWeights(),
    private val halfLifeDays: Double = 30.0,
    private val usageCap: Int = 20,
) {
    fun recency(item: MemoryItem, now: Long): Double {
        if (item.pinned) return 1.0
        val reference = maxOf(item.lastUsedAt, item.createdAt)
        val ageDays = ((now - reference).coerceAtLeast(0)).toDouble() / DAY_MILLIS
        return 0.5.pow(ageDays / halfLifeDays)
    }

    fun usage(item: MemoryItem): Double =
        (ln(1.0 + item.useCount.coerceAtLeast(0)) / ln(1.0 + usageCap)).coerceIn(0.0, 1.0)

    fun score(item: MemoryItem, textRelevance: Double, now: Long): Double =
        weights.text * textRelevance.coerceIn(0.0, 1.0) +
            weights.recency * recency(item, now) +
            weights.importance * (item.importance.coerceIn(0, 100) / 100.0) +
            weights.usage * usage(item)

    fun rank(candidates: List<Pair<MemoryItem, Double>>, now: Long, limit: Int): List<MemoryItem> =
        candidates
            .filter { it.first.status == MemoryStatus.ACTIVE }
            .map { (item, relevance) -> item to score(item, relevance, now) }
            .sortedWith(compareByDescending<Pair<MemoryItem, Double>> { it.second }.thenBy { it.first.id })
            .take(limit)
            .map { it.first }

    companion object {
        const val DAY_MILLIS = 86_400_000L
    }
}
