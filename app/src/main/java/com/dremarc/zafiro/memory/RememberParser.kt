package com.dremarc.zafiro.memory

data class RememberRequest(val fact: String, val kind: MemoryKind)

object RememberParser {
    private const val MAX_FACT = 500
    private const val MIN_FACT = 3

    private val lead = "^\\s*(?:(?:oye|hola|por favor|porfa|zafiro|z4firo|hey)[,.!\\s]+)*"
    private val spanish = Regex(
        lead + "(?:recuerda|acu[eé]rdate|no\\s+olvides|ten\\s+en\\s+cuenta)\\s+(?:de\\s+que|el\\s+hecho\\s+de\\s+que|que|de)\\s+(.+)$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val english = Regex(
        lead + "(?:please\\s+)?(?:remember|keep\\s+in\\s+mind)(?:\\s+that)?\\s+(.+)$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val episodic = Regex("(?i)\\b(hoy|ayer|anoche|esta\\s+(?:ma[nñ]ana|tarde|noche)|today|yesterday|last\\s+night)\\b")
    private val procedural = Regex("(?i)^(?:para\\b.+?,|cuando\\b.+?,|siempre\\b|nunca\\b|when\\b.+?,|always\\b|never\\b|if\\b.+?,)")

    fun parse(text: String): RememberRequest? {
        val input = text.trim()
        val match = spanish.find(input) ?: english.find(input) ?: return null
        val fact = match.groupValues[1].trim().trimEnd('.', '!', ' ')
        if (fact.length < MIN_FACT || fact.length > MAX_FACT) return null
        val kind = when {
            procedural.containsMatchIn(fact) -> MemoryKind.PROCEDURAL
            episodic.containsMatchIn(fact) -> MemoryKind.EPISODIC
            else -> MemoryKind.SEMANTIC
        }
        return RememberRequest(fact, kind)
    }
}

object AboutMeParser {
    private const val MAX_TEXT = 160
    private val lead = "^\\s*(?:(?:oye|hola|bueno|zafiro|z4firo)[,.!\\s]+)*(?:a\\s+m[ií]\\s+|yo\\s+)?"
    private val statement = Regex(
        lead + "(?:me llamo|mi (?:nombre|cumpleaños|carrera|trabajo|equipo|ciudad) es|mi [\\p{L} ]{2,30} favorit[oa] es|" +
            "(?:no )?me (?:gusta|gustan|encanta|encantan)|prefiero|estudio en|estudio la|trabajo (?:en|como|de)|vivo en|" +
            "soy (?:al[eé]rgic[oa]|vegetarian[oa]|vegan[oa]|estudiante)|odio)\\s+\\S.*$",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val reaction = Regex("(?i)\\b(?:es[oe]|esa|esos|esas|esto|este|esta|c[oó]mo|tu|tus|que)\\b|[?¿\\n]")

    fun parse(text: String): RememberRequest? {
        val input = text.trim().trimEnd('.', '!', ' ')
        if (input.length > MAX_TEXT || reaction.containsMatchIn(input) || !statement.matches(input)) return null
        return RememberRequest(input, MemoryKind.SEMANTIC)
    }
}
