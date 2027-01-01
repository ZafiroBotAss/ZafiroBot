package com.dremarc.zafiro.data.voice

/**
 * Prepara texto para la voz: quita markdown, enlaces y emojis, y en español expande abreviaturas,
 * fechas, horas con a. m./p. m., monedas y porcentajes. Luego lo parte en frases cortas.
 * Todas las expresiones se compilan una sola vez.
 */
object SpeechText {
    const val MAX_CHUNK = AudioTuning.Speech.MAX_CHUNK
    const val PAUSE_MS = AudioTuning.Speech.PAUSE_MS
    /** Primera parte corta, para que la voz arranque antes. */
    const val LEAD_MAX = AudioTuning.Speech.LEAD_MAX
    const val LEAD_MIN = AudioTuning.Speech.LEAD_MIN

    private val FENCE = Regex("```\\w*")
    private val LINK = Regex("\\[([^\\]]*)]\\([^)]*\\)")
    private val URL = Regex("(?:https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)
    private val LINE_MARKS = Regex("(?m)^\\s*(?:#{1,6}\\s*|>\\s*|[-*+•]\\s+|\\d+[.)]\\s+)")
    private val EMPHASIS = Regex("(\\*{1,3}|_{1,3}|~~)(\\S(?:.*?\\S)?)\\1")
    private val SYMBOLS = Regex("[`|*#]+")
    private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE0F}\\x{200D}\\x{20E3}]")
    private val SPACES = Regex("[ \\t\\x{00A0}]+")
    private val LINE_END = Regex("\\s*\\n+\\s*")
    private val ENDS_SENTENCE = Regex("[.!?…:;,]$")
    private val CLAUSE_MARK = Regex("[,;:](?=\\s)")
    private val CONJUNCTION = Regex(
        "\\s(?=(?:y|e|o|u|pero|porque|aunque|cuando|pues|and|but|because|when|mais|et|ou|parce|mas|quando)\\s)",
        RegexOption.IGNORE_CASE,
    )

    private val DATE = Regex("\\b(\\d{1,2})/(\\d{1,2})/(\\d{2,4})\\b")
    private val AMPM = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*([ap])\\.?\\s?m\\.?(?=\\s|$|[,;:!?])", RegexOption.IGNORE_CASE)
    private val SOLES = Regex("\\bS/\\.?\\s?(\\d+(?:[.,]\\d+)*)")
    private val DOLLARS = Regex("(?:US)?\\$\\s?(\\d+(?:[.,]\\d+)*)")
    private val EUROS = Regex("€\\s?(\\d+(?:[.,]\\d+)*)|(\\d+(?:[.,]\\d+)*)\\s?€")
    private val PERCENT = Regex("(\\d)\\s?%")
    private val DEGREES = Regex("(\\d)\\s?°\\s?C\\b|(\\d)\\s?º\\s?C\\b|(\\d)\\s?°")
    private val KMH = Regex("(\\d)\\s?km/h\\b", RegexOption.IGNORE_CASE)
    private val KM = Regex("(\\d)\\s?km\\b", RegexOption.IGNORE_CASE)

    private val ABBREVIATIONS = listOf(
        "p. ej." to "por ejemplo", "p.ej." to "por ejemplo", "aprox." to "aproximadamente", "etc." to "etcétera",
        "Sr." to "señor", "Sra." to "señora", "Srta." to "señorita", "Dr." to "doctor", "Dra." to "doctora",
        "Ud." to "usted", "Uds." to "ustedes", "Av." to "avenida", "núm." to "número", "pág." to "página",
    ).map { (short, long) -> Regex("(?<![\\p{L}])" + Regex.escape(short)) to long }

    private val MONTHS = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    /** Texto limpio para leer en voz alta en [language] (etiqueta como "es" o "es-PE"). */
    fun forSpeech(text: String, language: String = "es"): String {
        var out = text.replace(FENCE, " ").replace(LINK, "$1").replace(URL, " ").replace(LINE_MARKS, "")
        out = EMPHASIS.replace(out) { it.groupValues[2] }
        out = out.replace(SYMBOLS, " ")
        if (language.isBlank() || language.startsWith("es", ignoreCase = true)) out = spanish(out)
        out = out.replace(EMOJI, "")
        // Un salto de línea sin puntuación es el final de una idea: se lee con pausa.
        out = LINE_END.split(out).map { it.replace(SPACES, " ").trim() }.filter { it.isNotEmpty() }
            .joinToString(" ") { if (ENDS_SENTENCE.containsMatchIn(it)) it else "$it." }
        return pauses(out.replace(SPACES, " ").trim())
    }

    private val SPACE_BEFORE_MARK = Regex(" +(?=[,;:!?]|[.…](?:\\s|$))")
    private val REPEATED_MARK = Regex("([,;:!?])\\1+")
    private val LONG_DOTS = Regex("\\.{4,}")
    private val MARK_GLUED = Regex("(?<=[,;:])(?=[\\p{L}¿¡])|(?<=[!?])(?=[\\p{L}¿¡\\d])|(?<=\\p{Ll}[.])(?=\\p{Lu})")

    fun pauses(text: String): String {
        var out = LONG_DOTS.replace(text, "...")
        out = REPEATED_MARK.replace(out, "$1")
        out = SPACE_BEFORE_MARK.replace(out, "")
        out = MARK_GLUED.replace(out, " ")
        return out.replace(SPACES, " ").trim()
    }

    internal fun spanish(text: String): String {
        var out = text
        for ((pattern, long) in ABBREVIATIONS) out = pattern.replace(out, long)
        out = AMPM.replace(out) { m ->
            val hour = m.groupValues[1].toInt()
            val minutes = m.groupValues[2]
            val time = if (minutes.isEmpty() || minutes == "00") "$hour" else "$hour:$minutes"
            val part = when {
                m.groupValues[3].equals("a", ignoreCase = true) -> if (hour == 12) "de la noche" else "de la mañana"
                hour == 12 -> "del mediodía"
                hour in 1..7 -> "de la tarde"
                else -> "de la noche"
            }
            "$time $part"
        }
        out = DATE.replace(out) { m ->
            val day = m.groupValues[1].toInt()
            val month = m.groupValues[2].toInt()
            if (day !in 1..31 || month !in 1..12) return@replace m.value
            val year = m.groupValues[3]
            val y = when (year.length) { 2 -> " de 20$year"; 4 -> " de $year"; else -> return@replace m.value }
            "$day de ${MONTHS[month - 1]}$y"
        }
        out = SOLES.replace(out) { "${it.groupValues[1]} soles" }
        out = DOLLARS.replace(out) { "${it.groupValues[1]} dólares" }
        out = EUROS.replace(out) { "${it.groupValues[1].ifEmpty { it.groupValues[2] }} euros" }
        out = PERCENT.replace(out, "$1 por ciento")
        out = DEGREES.replace(out) { m ->
            val digit = m.groupValues.drop(1).first { it.isNotEmpty() }
            "$digit grados"
        }
        out = KMH.replace(out, "$1 kilómetros por hora")
        out = KM.replace(out, "$1 kilómetros")
        return out
    }

    /** Partes cortas para la voz: frases y, si una es muy larga, sus comas o puntos y coma. */
    fun chunks(text: String, max: Int = MAX_CHUNK): List<String> {
        val out = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            val end = sentenceEnd(text, start, final = true)
            val piece = text.substring(start, if (end < 0) text.length else end).trim()
            if (piece.isNotEmpty()) splitLong(piece, max, out)
            if (end < 0) break
            start = end
        }
        return out
    }

    /**
     * Parte solo la primera frase en un trozo corto (hasta [max] letras) por una coma, dos puntos o
     * una conjunción, para que la voz empiece antes. Sin un corte natural se deja entera.
     */
    fun lead(parts: List<String>, max: Int = LEAD_MAX, min: Int = LEAD_MIN): List<String> {
        val first = parts.firstOrNull() ?: return parts
        if (first.length <= max) return parts
        val window = first.substring(0, max + 1)
        val cut = CLAUSE_MARK.findAll(window).map { it.range.first + 1 }.lastOrNull { it in min..max }
            ?: CONJUNCTION.findAll(window).map { it.range.first }.lastOrNull { it in min..max }
            ?: return parts
        val rest = first.substring(cut).trim()
        if (rest.length < min / 2) return parts
        return listOf(first.substring(0, cut).trim(), rest) + parts.drop(1)
    }

    private fun splitLong(sentence: String, max: Int, out: MutableList<String>) {
        var rest = sentence
        while (rest.length > max) {
            val window = rest.substring(0, max)
            val cut = maxOf(window.lastIndexOf(", "), window.lastIndexOf("; "), window.lastIndexOf(": "))
                .takeIf { it > max / 3 }?.plus(1)
                ?: window.lastIndexOf(' ').takeIf { it > max / 3 }
                ?: max
            out += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) out += rest
    }

    /**
     * Índice justo después del final de la frase que empieza en [from], o -1 si aún no termina.
     * Un punto cuenta si le sigue un espacio (o el final del texto cuando [final]); no corta en
     * "3.5" ni tras abreviaturas como "Sr.".
     */
    fun sentenceEnd(text: CharSequence, from: Int, final: Boolean): Int {
        var i = from
        while (i < text.length) {
            val c = text[i]
            if (c == '\n') return i + 1
            if (c == '.' || c == '!' || c == '?' || c == '…') {
                var j = i + 1
                while (j < text.length && (text[j] == '.' || text[j] == '!' || text[j] == '?' || text[j] == '"' || text[j] == '»' || text[j] == ')')) j++
                val atEnd = j >= text.length
                if ((atEnd && final) || (!atEnd && text[j].isWhitespace())) {
                    if (c != '.' || !isAbbreviation(text, from, i)) return j
                }
                i = j
                continue
            }
            i++
        }
        return -1
    }

    private fun isAbbreviation(text: CharSequence, from: Int, dot: Int): Boolean {
        var k = dot
        while (k > from && text[k - 1].isLetter()) k--
        val word = text.subSequence(k, dot).toString().lowercase()
        return word in SHORT_WORDS
    }

    private val SHORT_WORDS = setOf(
        "sr", "sra", "srta", "dr", "dra", "ud", "uds", "aprox", "ej", "av", "núm", "pág", "vs", "mr", "mrs", "st",
    )
}
