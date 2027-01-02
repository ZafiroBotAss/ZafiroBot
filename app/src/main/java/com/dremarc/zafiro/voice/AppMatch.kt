package com.dremarc.zafiro.voice

sealed interface AppMatch {
    data class Found(val app: Pair<String, String>) : AppMatch
    data class Ambiguous(val options: List<Pair<String, String>>) : AppMatch
    data object None : AppMatch
}

object AppMatcher {
    private const val MIN_FUZZY_LENGTH = 4
    private const val LONG_FUZZY_LENGTH = 6
    private const val MAX_OPTIONS = 3

    private class Cached(val snapshot: List<Pair<String, String>>, val folded: List<Pair<Pair<String, String>, String>>)

    @Volatile private var cached: Cached? = null

    private fun foldedFor(apps: List<Pair<String, String>>): List<Pair<Pair<String, String>, String>> {
        cached?.let { if (it.snapshot == apps) return it.folded }
        val folded = apps.map { it to fold(it.first) }
        cached = Cached(ArrayList(apps), folded)
        return folded
    }

    fun resolve(name: String, apps: List<Pair<String, String>>): AppMatch {
        val folded = foldedFor(apps)
        val raw = fold(name).trim()
        if (raw.isEmpty()) return AppMatch.None
        if (AppAliases.isWeak(name)) return weak(name, raw, folded)
        val canonical = AppAliases.canonical(name)
        if (canonical != null) {
            // App conocida («yutub» -> YouTube): solo la instalada con ese nombre; nunca una parecida de otra cosa.
            val wanted = fold(canonical).trim()
            aliasExact(wanted, folded)?.let { return AppMatch.Found(it) }
            if (raw != wanted) exact(raw, folded)?.let { return AppMatch.Found(it) }
            return AppMatch.None
        }
        exact(raw, folded)?.let { return AppMatch.Found(it) }
        return fuzzy(raw.replace(" ", ""), folded)
    }

    /**
     * Lectura dudosa de una app conocida («club» por «Claude»): si solo está la conocida, esa; si solo hay una app
     * real con ese nombre exacto, esa; si hay más de una opción (o solo una parecida por el principio), se pregunta.
     */
    private fun weak(name: String, raw: String, folded: List<Pair<Pair<String, String>, String>>): AppMatch {
        val known = AppAliases.likely(name)?.let { aliasExact(fold(it).trim(), folded) }
        val literal = folded.firstOrNull { it.second == raw }?.first
        val partial = folded.filter { it.second.startsWith("$raw ") || raw in it.second.split(' ', '-', '.') }.map { it.first }
        val options = (listOfNotNull(known, literal) + partial).distinctBy { it.second }.take(MAX_OPTIONS)
        return when {
            options.isEmpty() -> AppMatch.None
            options.size == 1 && (known != null || literal != null) -> AppMatch.Found(options[0])
            else -> AppMatch.Ambiguous(options)
        }
    }

    private fun aliasExact(wanted: String, folded: List<Pair<Pair<String, String>, String>>): Pair<String, String>? =
        folded.firstOrNull { it.second == wanted }?.first
            ?: folded.firstOrNull { it.second.startsWith(wanted) }?.first
            ?: folded.firstOrNull { wanted in it.second.split(' ', '-', '.') }?.first
            ?: folded.firstOrNull { it.second.length >= 4 && wanted.startsWith(it.second) }?.first

    private fun exact(wanted: String, folded: List<Pair<Pair<String, String>, String>>): Pair<String, String>? =
        folded.firstOrNull { it.second == wanted }?.first
            ?: folded.firstOrNull { it.second.startsWith(wanted) }?.first
            ?: folded.firstOrNull { wanted in it.second.split(' ', '-', '.') }?.first
            ?: folded.firstOrNull { wanted in it.second }?.first
            ?: folded.firstOrNull { it.second.length >= 3 && it.second in wanted }?.first

    private fun fuzzy(wanted: String, folded: List<Pair<Pair<String, String>, String>>): AppMatch {
        val limit = when {
            wanted.length < MIN_FUZZY_LENGTH -> return AppMatch.None
            wanted.length < LONG_FUZZY_LENGTH -> 1
            else -> 2
        }
        val scored = folded.mapNotNull { (app, label) ->
            val forms = listOf(label.replace(" ", "")) + label.split(' ', '-', '.').filter { it.length >= MIN_FUZZY_LENGTH }
            val best = forms.minOf { distance(wanted, it) }
            if (best <= limit + 1) app to best else null
        }.sortedBy { it.second }
        val top = scored.firstOrNull()?.second ?: return AppMatch.None
        if (top > limit) return AppMatch.None
        val close = scored.filter { it.second <= top + 1 }.map { it.first }.distinctBy { it.second }
        return if (close.size == 1) AppMatch.Found(close.first()) else AppMatch.Ambiguous(close.take(3))
    }

    internal fun distance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev
            prev = cur
            cur = t
        }
        return prev[b.length]
    }
}
