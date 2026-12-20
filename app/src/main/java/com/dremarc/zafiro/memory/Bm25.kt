package com.dremarc.zafiro.memory

import kotlin.math.ln

object Bm25 {
    private const val K1 = 1.2
    private const val B = 0.75

    fun scores(query: List<String>, docs: List<List<String>>): List<Double> {
        if (docs.isEmpty()) return emptyList()
        val terms = query.distinct()
        if (terms.isEmpty()) return docs.map { 0.0 }
        val count = docs.size.toDouble()
        val avgLength = docs.sumOf { it.size }.toDouble().coerceAtLeast(1.0) / count
        val frequencies = docs.map { doc -> doc.groupingBy { it }.eachCount() }
        val idf = terms.associateWith { term ->
            val n = frequencies.count { term in it }.toDouble()
            ln(1.0 + (count - n + 0.5) / (n + 0.5))
        }
        return docs.indices.map { index ->
            val length = docs[index].size.toDouble()
            terms.sumOf { term ->
                val tf = (frequencies[index][term] ?: 0).toDouble()
                if (tf == 0.0) 0.0 else idf.getValue(term) * (tf * (K1 + 1)) / (tf + K1 * (1 - B + B * length / avgLength))
            }
        }
    }

    fun normalized(query: List<String>, docs: List<List<String>>): List<Double> {
        val raw = scores(query, docs)
        val max = raw.maxOrNull() ?: return raw
        return if (max <= 0.0) raw.map { 0.0 } else raw.map { it / max }
    }
}
