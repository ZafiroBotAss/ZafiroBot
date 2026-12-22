package com.dremarc.zafiro.memory

/** Lee peticiones como «olvida que me gusta el té» y devuelve lo que hay que olvidar. */
object ForgetParser {
    private const val MIN_TEXT = 3
    private const val MAX_TEXT = 300

    private val lead = "^\\s*(?:(?:oye|hola|por favor|porfa|zafiro|z4firo|hey)[,.!\\s]+)*"
    private val spanish = Regex(
        lead + "(?:olv[ií]da(?:te)?|ya\\s+no\\s+recuerdes|borra\\s+de\\s+tu\\s+memoria|quita\\s+de\\s+tu\\s+memoria)" +
            "\\s+(?:(?:de\\s+que|lo\\s+de\\s+que|lo\\s+de|que|de)(?![\\p{L}\\p{N}])\\s*)?(.+)$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val english = Regex(
        lead + "(?:please\\s+)?(?:forget|don'?t\\s+remember)(?:\\s+(?:that|about))?\\s+(.+)$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    fun parse(text: String): String? {
        val input = text.trim()
        val match = spanish.find(input) ?: english.find(input) ?: return null
        val what = match.groupValues[1].trim().trimEnd('.', '!', ' ')
        if (what.length < MIN_TEXT || what.length > MAX_TEXT) return null
        // «olvídalo», «olvida eso»: sin nada concreto que buscar.
        if (TextNormalizer.tokens(what).isEmpty()) return null
        return what
    }
}
