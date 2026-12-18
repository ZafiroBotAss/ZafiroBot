package com.dremarc.zafiro.system

import java.text.Normalizer

data class AppEntry(val label: String, val packageName: String)

/** Búsqueda difusa de aplicaciones por nombre, sin acentos ni mayúsculas. */
object AppSearch {
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Puntuación 0..100; 0 si no se parece. */
    fun score(query: String, label: String): Int {
        val q = normalize(query)
        val l = normalize(label)
        if (q.isEmpty() || l.isEmpty()) return 0
        if (q == l) return 100
        if (l.startsWith(q)) return 90
        if (l.split(' ').any { it.startsWith(q) }) return 80
        if (l.contains(q)) return 70
        val compactQ = q.replace(" ", "")
        val compactL = l.replace(" ", "")
        if (compactL.contains(compactQ)) return 65
        if (compactQ.length < 4) return 0
        val tolerance = compactQ.length / 3
        val distance = minOf(levenshtein(compactQ, compactL), l.split(' ').minOf { levenshtein(compactQ, it) })
        if (distance <= tolerance) return 60 - distance * 5
        return 0
    }

    fun search(query: String, apps: List<AppEntry>, limit: Int = 5): List<AppEntry> =
        apps.map { it to score(query, it.label) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<AppEntry, Int>> { it.second }.thenBy { it.first.label.length })
            .take(limit)
            .map { it.first }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
