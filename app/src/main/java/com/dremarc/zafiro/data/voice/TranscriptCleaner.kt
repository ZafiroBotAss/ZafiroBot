package com.dremarc.zafiro.data.voice

/**
 * Limpia lo que devuelve el reconocedor. Puro y sin Android. Los motores no dan las pausas, así
 * que la puntuación sale de las palabras (pregunta o no) y no del silencio.
 */
object TranscriptCleaner {

    /** Para órdenes y dictado: muletillas, palabras repetidas, horas y números. */
    fun clean(text: String): String {
        val words = text.trim().split(SPACES).filter { it.isNotEmpty() && !isFiller(it) }
        return SpanishNumbers.normalize(dropRepeats(words).joinToString(" "))
    }

    /** Para dictados y mensajes: además, mayúscula inicial y punto final si el motor no puso ninguno. */
    fun dictation(text: String): String = punctuate(clean(text))

    internal fun isFiller(word: String): Boolean = FILLER.matches(word.lowercase().trim(',', '.', '…'))

    /** «abre abre YouTube» → «abre YouTube». Los números se dejan: «dos dos» puede ser un código. */
    internal fun dropRepeats(words: List<String>): List<String> {
        val out = ArrayList<String>(words.size)
        for (w in words) {
            val last = out.lastOrNull()
            if (last != null && last.equals(w, ignoreCase = true) && w.any(Char::isLetter) && SpanishNumbers.value(listOf(w)) == null) continue
            out += w
        }
        return out
    }

    internal fun punctuate(text: String): String {
        val t = text.trim()
        if (t.isEmpty()) return t
        if (PUNCTUATION.containsMatchIn(t)) return t.replaceFirstChar(Char::uppercaseChar)
        val withCommas = t.replace(BEFORE_BUT, ", $1")
        val first = withCommas.substringBefore(' ').lowercase()
        return if (first in QUESTION_WORDS || withCommas.lowercase().startsWith("por qué")) {
            "¿" + withCommas.replaceFirstChar(Char::uppercaseChar) + "?"
        } else {
            withCommas.replaceFirstChar(Char::uppercaseChar) + "."
        }
    }

    private val SPACES = Regex("\\s+")
    private val FILLER = Regex("""(?:e+h+|e+m+|m{2,}|h?m{2,}|a+h+|u+m+|u+h+|ehm+|mmm+h*)""")
    // Los dos puntos de una hora (8:30) no cuentan como puntuación del motor.
    private val PUNCTUATION = Regex("""[.,;!?¿¡]|(?<!\d):(?!\d)""")
    private val BEFORE_BUT = Regex("""(?<=\S) (pero|sino)(?= )""")
    // Solo con tilde: «que» o «como» sin tilde suelen empezar frases que no preguntan.
    private val QUESTION_WORDS = setOf(
        "qué", "cómo", "cuándo", "dónde", "adónde", "quién", "quiénes", "cuál", "cuáles", "cuánto", "cuánta", "cuántos", "cuántas",
    )
}

/** Números y horas dichos en palabras → cifras, solo donde ayuda («las ocho y media», «veinte minutos»). */
object SpanishNumbers {

    /** Valor de 0 a 99 de una o más palabras («veintitrés», «treinta y cinco»); null si no lo es. */
    fun value(words: List<String>): Int? {
        if (words.isEmpty()) return null
        val w = words.map { strip(it) }
        if (w.size == 1) return UNITS[w[0]] ?: TENS[w[0]]
        if (w.size == 3 && w[1] == "y") {
            val tens = TENS[w[0]] ?: return null
            val unit = UNITS[w[2]]?.takeIf { it in 1..9 } ?: return null
            if (tens < 30) return null
            return tens + unit
        }
        return null
    }

    fun mentionsNumber(text: String): Boolean = text.split(' ').any {
        val w = strip(it)
        w !in SINGULAR && (w in UNITS || w in TENS)
    }

    fun normalize(text: String): String {
        if (text.isBlank()) return text
        return replaceNumbers(replaceTimes(text))
    }

    /**
     * «las ocho y media» → «las 8:30»; «las siete menos cuarto» → «las 6:45». Una hora sola solo
     * cambia si se ve que es hora («a las ocho», «las ocho de la noche»): «llévate las dos» no.
     */
    internal fun replaceTimes(text: String): String = TIME.replace(text) { m ->
        val article = m.groupValues[1]
        val hour = HOURS[strip(m.groupValues[2])] ?: return@replace m.value
        val tail = m.groupValues[3].trim().lowercase()
        val (h, minute) = when {
            tail.isEmpty() -> {
                val before = text.substring(0, m.range.first).lowercase()
                val after = text.substring(m.range.last + 1).lowercase()
                return@replace if (BEFORE_HOUR.containsMatchIn(before) || AFTER_HOUR.containsMatchIn(after)) "$article $hour" else m.value
            }
            tail == "en punto" -> hour to 0
            tail == "y media" -> hour to 30
            tail == "y cuarto" -> hour to 15
            tail == "menos cuarto" -> (if (hour == 1) 12 else hour - 1) to 45
            // «y una» suele ser «y una amiga», no un minuto.
            tail.startsWith("y ") && tail.removePrefix("y ") !in SINGULAR ->
                hour to (value(tail.removePrefix("y ").split(' '))?.takeIf { it in 2..59 } ?: return@replace m.value)
            else -> return@replace m.value
        }
        "$article $h:" + minute.toString().padStart(2, '0')
    }

    /** Número en palabras seguido de una unidad: «veinte minutos» → «20 minutos». */
    internal fun replaceNumbers(text: String): String = BEFORE_UNIT.replace(text) { m ->
        val words = m.groupValues[1].trim()
        if (words.lowercase() in SINGULAR) return@replace m.value
        val n = value(words.split(' ')) ?: return@replace m.value
        "$n " + m.groupValues[2]
    }

    private val SINGULAR = setOf("un", "una", "uno")

    private fun strip(word: String) = word.lowercase().trim(',', '.')

    private val UNITS = mapOf(
        "cero" to 0, "uno" to 1, "un" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6,
        "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "trece" to 13, "catorce" to 14,
        "quince" to 15, "dieciséis" to 16, "dieciseis" to 16, "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19,
        "veintiuno" to 21, "veintiún" to 21, "veintiuna" to 21, "veintidós" to 22, "veintidos" to 22, "veintitrés" to 23,
        "veintitres" to 23, "veinticuatro" to 24, "veinticinco" to 25, "veintiséis" to 26, "veintiseis" to 26,
        "veintisiete" to 27, "veintiocho" to 28, "veintinueve" to 29,
    )
    private val TENS = mapOf(
        "veinte" to 20, "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60, "setenta" to 70,
        "ochenta" to 80, "noventa" to 90, "cien" to 100,
    )
    private val HOURS = mapOf(
        "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8,
        "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12,
    )

    private const val NUM = """(?:veinti\p{L}+|dieci\p{L}+|(?:treinta|cuarenta|cincuenta|sesenta|setenta|ochenta|noventa)(?: y \p{L}+)?|cero|uno|un|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce|quince|veinte|cien)"""
    private val TIME = Regex(
        """(?i)\b(las|la)\s+(una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce)\b((?:\s+(?:en punto|y media|y cuarto|menos cuarto|y $NUM))?)""",
    )
    private val BEFORE_HOUR = Regex("""(?:^|\s)(?:a|desde|hasta|para|son|es)\s*$""")
    private val AFTER_HOUR = Regex("""^\s+(?:de la (?:mañana|tarde|noche|madrugada)|del (?:día|mediodía))""")
    private val BEFORE_UNIT = Regex(
        """(?i)\b($NUM)\s+(segundos?|minutos?|horas?|d[ií]as?|semanas?|meses|a[ñn]os|veces|por ciento|soles|d[oó]lares|pesos|euros|metros|kil[oó]metros|kilos|grados)\b""",
    )
}
