package com.dremarc.zafiro.memory

enum class MemoryKind { EPISODIC, SEMANTIC, PROCEDURAL }

enum class MemorySource { USER, ASSISTANT, OBSIDIAN, INFERRED }

enum class MemoryStatus { ACTIVE, SUPERSEDED, QUARANTINED, ARCHIVED }

data class MemoryItem(
    val id: String,
    val kind: MemoryKind,
    val text: String,
    val tags: List<String> = emptyList(),
    val source: MemorySource,
    val importance: Int = 50,
    val createdAt: Long,
    val lastUsedAt: Long = createdAt,
    val useCount: Int = 0,
    val pinned: Boolean = false,
    val status: MemoryStatus = MemoryStatus.ACTIVE,
    val supersededBy: String? = null,
    val ref: String = "",
)

object TextNormalizer {
    private val marks = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{Nd}]+")
    private val stopwords = setOf(
        "a", "al", "algo", "ante", "con", "como", "contra", "cual", "de", "del", "desde", "donde", "el", "ella",
        "en", "entre", "es", "esa", "ese", "eso", "esta", "este", "esto", "la", "las", "le", "les", "lo", "los",
        "me", "mi", "mis", "muy", "no", "nos", "o", "para", "pero", "por", "que", "se", "si", "sin", "sobre",
        "su", "sus", "te", "tu", "tus", "un", "una", "uno", "y", "ya", "yo", "soy", "son", "fue", "era", "ser",
        "the", "an", "and", "or", "of", "to", "in", "on", "for", "is", "are", "was", "it", "my", "your", "that",
        "this", "with", "as", "at", "by", "be", "do", "does", "i", "you", "he", "she", "we", "they",
    )

    fun normalize(text: String): String =
        java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace(marks, "")
            .lowercase()
            .replace(separators, " ")
            .trim()

    fun tokens(text: String): List<String> =
        normalize(text).split(' ')
            .filter { it.length >= 2 && it !in stopwords }
            .map(::stem)

    fun tokenSet(text: String): Set<String> = tokens(text).toSet()

    private fun stem(token: String): String = when {
        token.length > 5 && token.endsWith("es") -> token.dropLast(2)
        token.length > 4 && token.endsWith("s") -> token.dropLast(1)
        else -> token
    }
}
