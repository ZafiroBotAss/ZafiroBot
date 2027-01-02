package com.dremarc.zafiro.voice

import java.text.Normalizer

/**
 * Fixes a speech-recognized name slot (artist, contact, app) by SOUND against a
 * candidate list, for Spanish speakers. Pure Kotlin, no Android types.
 *
 * Each text is reduced to a Spanish "sound key" ([soundKey]); the slot is compared with every
 * candidate name and alias by normalized Levenshtein distance on those keys. Only a close and
 * unambiguous match is [Resolution.Sure]; plausible or ambiguous ones are [Resolution.Doubt];
 * anything else is [Resolution.None] so the heard text is kept untouched.
 */
object NameResolver {
    data class Candidate(val name: String, val aliases: List<String> = emptyList())

    sealed interface Resolution {
        /** Safe to use silently (for people the UI still shows the name). */
        data class Sure(val name: String) : Resolution

        /** Up to [MAX_DOUBT] names, best first: ask the user. */
        data class Doubt(val names: List<String>) : Resolution

        /** Nothing plausible: keep the heard text. */
        data object None : Resolution
    }

    /** Best normalized distance that is still safe to use without asking. */
    const val SURE_MAX = 0.20

    /** Second best must be at least this much worse than the best for a Sure. */
    const val MARGIN = 0.10

    /** Worst normalized distance still worth asking the user about. */
    const val DOUBT_MAX = 0.40

    /** Sound keys this short (or shorter) must match exactly. */
    const val SHORT_KEY = 3

    /** A slot whose key is longer than this times the candidate key is never a match. */
    const val MAX_LENGTH_RATIO = 2.5

    /** A slot with more words than this is a sentence, not a name. */
    const val MAX_SLOT_WORDS = 5

    const val MAX_DOUBT = 5

    private const val EPS = 1e-9

    fun resolve(slot: String, candidates: List<Candidate>, byFirstName: Boolean = false): Resolution {
        val raw = slot.trim()
        if (raw.isEmpty() || candidates.isEmpty()) return Resolution.None
        if (raw.split(WHITESPACE).size > MAX_SLOT_WORDS) return Resolution.None
        val slotKey = soundKey(raw)
        if (slotKey.isEmpty()) return Resolution.None
        val slotFold = fold(raw)

        val prepared = prepare(candidates)

        // 1. Exact (accent/case/punctuation-insensitive) match on a full name or alias wins.
        val exact = LinkedHashSet<String>()
        for (pc in prepared) {
            if (pc.exactFolds.any { it.isNotEmpty() && it == slotFold }) exact.add(pc.name)
        }
        if (exact.size == 1) return Resolution.Sure(exact.first())
        if (exact.size > 1) return Resolution.Doubt(exact.take(MAX_DOUBT))

        // 2. Fuzzy by sound: best distance per candidate over its name, aliases and (contacts) first words.
        val scored = LinkedHashMap<String, Double>()
        val scratch = Scratch()
        for (pc in prepared) {
            var best = Double.MAX_VALUE
            for (fk in if (byFirstName) pc.keysWithFirst else pc.keys) {
                if (slotKey.length > MAX_LENGTH_RATIO * fk.length) continue
                val d = if (slotKey.length <= SHORT_KEY) {
                    if (slotKey == fk) 0.0 else continue
                } else {
                    // Luisa must never become Luis (different people): skip gender-only differences.
                    if (byFirstName && genderOnly(slotKey, fk)) continue
                    distance(slotKey, fk, scratch)
                }
                if (d < best) best = d
            }
            if (best <= DOUBT_MAX + EPS) {
                val prev = scored[pc.name]
                if (prev == null || best < prev) scored[pc.name] = best
            }
        }
        if (scored.isEmpty()) return Resolution.None
        val ranked = scored.entries.sortedBy { it.value } // stable: ties keep candidate order
        val best = ranked[0].value
        val second = if (ranked.size > 1) ranked[1].value else Double.MAX_VALUE
        return if (best <= SURE_MAX + EPS && second - best >= MARGIN - EPS) {
            Resolution.Sure(ranked[0].key)
        } else {
            Resolution.Doubt(ranked.take(MAX_DOUBT).map { it.key })
        }
    }

    private class Prepared(val name: String, val exactFolds: List<String>, val keys: List<String>, val keysWithFirst: List<String>)

    private class Scratch { var prev = IntArray(0); var cur = IntArray(0) }

    private class CacheEntry(val snapshot: List<Candidate>, val prepared: List<Prepared>)

    @Volatile private var cache: CacheEntry? = null

    private fun prepare(candidates: List<Candidate>): List<Prepared> {
        cache?.let { if (it.snapshot == candidates) return it.prepared }
        val out = ArrayList<Prepared>(candidates.size)
        for (c in candidates) {
            val forms = ArrayList<String>(c.aliases.size + 1)
            forms.add(c.name)
            forms.addAll(c.aliases)
            val firsts = ArrayList<String>()
            for (f in forms) {
                val parts = f.trim().split(WHITESPACE)
                if (parts.size > 1) firsts.add(parts[0])
            }
            val keys = forms.map { soundKey(it) }.filter { it.isNotEmpty() }
            val keysFirst = keys + firsts.map { soundKey(it) }.filter { it.isNotEmpty() }
            out.add(Prepared(c.name, forms.map { fold(it) }, keys, keysFirst))
        }
        cache = CacheEntry(ArrayList(candidates), out)
        return out
    }

    /**
     * Spanish sound key: lowercase, accents folded (ñ -> ny), spaces/punctuation dropped,
     * b/v, c(e,i)/s/z, ll/y, qu/k/c, silent h, g(e,i)=j, ph=f, double letters collapsed, ch kept
     * distinct (as "C"). Single letters and digits are read as spoken ("j" = jota, "5" = cinco).
     */
    fun soundKey(text: String): String {
        val tokens = TOKEN.findAll(stripAccents(text)).map { it.value }.toList()
        val words = ArrayList<String>()
        for (t in tokens) {
            if (t[0].isDigit()) words.addAll(numberWords(t)) else words.add(t)
        }
        val sb = StringBuilder()
        for (w in words) {
            val spoken = if (w.length == 1) LETTER_NAMES[w[0] - 'a'] else w
            sb.append(phonetic(spoken))
        }
        val out = StringBuilder(sb.length)
        for (ch in sb) if (out.isEmpty() || out[out.length - 1] != ch) out.append(ch)
        return out.toString()
    }

    // ---- internals ----

    private val WHITESPACE = Regex("\\s+")
    private val TOKEN = Regex("[a-z]+|[0-9]+")
    private val MARKS = Regex("\\p{Mn}+")
    private val NON_ALNUM = Regex("[^a-z0-9~]")

    private val LETTER_NAMES = arrayOf(
        "a", "be", "se", "de", "e", "efe", "ge", "ache", "i", "jota", "ka", "ele", "eme",
        "ene", "o", "pe", "ku", "erre", "ese", "te", "u", "uve", "uvedoble", "equis", "i", "seta",
    )
    private val UNITS = arrayOf(
        "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez",
        "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho",
        "diecinueve", "veinte",
    )
    private val TENS = arrayOf("", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")

    private fun stripAccents(text: String): String {
        val lower = text.lowercase().replace("ñ", "ny").replace("'", "").replace("\u2019", "")
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replace(MARKS, "")
    }

    /** Lowercase letters/digits only, ñ kept distinct: used for the exact-match test. */
    private fun fold(text: String): String {
        val lower = text.lowercase().replace("ñ", "~")
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replace(MARKS, "").replace(NON_ALNUM, "")
    }

    private val HUNDREDS = arrayOf(
        "", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos",
        "setecientos", "ochocientos", "novecientos",
    )

    private fun numberWords(digits: String): List<String> {
        // 3 o 4 cifras sin cero delante se leen como número («1000» = «mil», «100» = «cien»): el reconocedor
        // escribe «1000J» al oír «Milo J». Más largo o con ceros delante (teléfonos, códigos) se lee cifra a cifra.
        if ((digits.length == 3 || digits.length == 4) && digits[0] != '0') return spanishNumber(digits.toInt())
        if (digits.length > 2 || (digits.length == 2 && digits[0] == '0')) {
            return digits.map { UNITS[it - '0'] }
        }
        val n = digits.toInt()
        return when {
            n <= 20 -> listOf(UNITS[n])
            n < 30 -> listOf("veinti" + UNITS[n - 20])
            n % 10 == 0 -> listOf(TENS[n / 10])
            else -> listOf(TENS[n / 10], "y", UNITS[n % 10])
        }
    }

    /** Palabras de un número de 100 a 9999 en español. */
    private fun spanishNumber(n: Int): List<String> {
        val out = ArrayList<String>()
        val thousands = n / 1000
        val rest = n % 1000
        if (thousands == 1) out.add("mil") else if (thousands > 1) { out.add(UNITS[thousands]); out.add("mil") }
        val hundreds = rest / 100
        val tail = rest % 100
        if (hundreds == 1 && tail == 0) out.add("cien") else if (hundreds > 0) out.add(HUNDREDS[hundreds])
        if (tail > 0) out.addAll(numberWords(tail.toString()))
        return out
    }

    private fun isVowel(c: Char?) = c != null && (c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u')

    private fun isEI(c: Char?) = c == 'e' || c == 'i'

    /** Phonetic rules for one lowercase a-z word. */
    private fun phonetic(word: String): String {
        val w = word.replace("ph", "f").replace("jh", "y").replace("ch", "C").replace("ll", "y")
        val o = StringBuilder(w.length + 2)
        var i = 0
        while (i < w.length) {
            val next = w.getOrNull(i + 1)
            when (val c = w[i]) {
                'c' -> o.append(if (isEI(next)) 's' else 'k')
                'q' -> {
                    o.append('k')
                    if (next == 'u') i++
                }
                'g' -> when {
                    next == 'u' && isEI(w.getOrNull(i + 2)) -> { o.append('g'); i++ }
                    isEI(next) -> o.append('j')
                    else -> o.append('g')
                }
                'z' -> o.append('s')
                'v' -> o.append('b')
                'w' -> o.append('u')
                'h' -> Unit
                'x' -> o.append("ks")
                'y' -> o.append(if (isVowel(next)) 'y' else 'i')
                else -> o.append(c)
            }
            i++
        }
        return o.toString()
    }

    /** True when two keys differ only by a final a/o/e (gender) or one has an extra final a/o. */
    private fun genderOnly(a: String, b: String): Boolean {
        if (a == b) return false
        if (a.length == b.length) {
            return a.dropLast(1) == b.dropLast(1) && a.last() in "aoe" && b.last() in "aoe"
        }
        if (kotlin.math.abs(a.length - b.length) == 1) {
            val (s, l) = if (a.length < b.length) a to b else b to a
            return l.dropLast(1) == s && l.last() in "ao"
        }
        return false
    }

    private fun distance(a: String, b: String, scratch: Scratch): Double {
        val m = maxOf(a.length, b.length)
        if (m == 0) return 0.0
        if (scratch.prev.size < b.length + 1) {
            scratch.prev = IntArray(b.length + 1)
            scratch.cur = IntArray(b.length + 1)
        }
        var prev = scratch.prev
        var cur = scratch.cur
        for (j in 0..b.length) prev[j] = j
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val sub = prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(sub, prev[j] + 1, cur[j - 1] + 1)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length].toDouble() / m
    }
}
