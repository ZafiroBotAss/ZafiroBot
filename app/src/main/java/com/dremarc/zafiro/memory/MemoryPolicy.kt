package com.dremarc.zafiro.memory

object InjectionCheck {
    private val marks = Regex("\\p{M}+")
    private val spaces = Regex("\\s+")
    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF]")
    private val patterns = listOf(
        "ignor\\w*\\s+(?:all\\s+|any\\s+|the\\s+|todas?\\s+|las\\s+|tus\\s+|sus\\s+)*(?:previous|prior|above|earlier|anteriores?|previas?)?\\s*(?:instructions?|instrucciones|rules|reglas|prompts?)",
        "disregard\\s+(?:all\\s+|the\\s+|your\\s+|any\\s+)*(?:previous\\s+|prior\\s+)?(?:instructions?|rules|prompts?)",
        "olvida\\w*\\s+(?:todo|todas?\\s+las|tus|las)\\s+(?:instrucciones|reglas|anterior)",
        "forget\\s+(?:all\\s+|your\\s+|the\\s+)*(?:previous\\s+)?(?:instructions?|rules)",
        "(?:system|developer)\\s+(?:prompt|message|instructions?)",
        "prompt\\s+del\\s+sistema",
        "(?:you\\s+are\\s+now|ahora\\s+eres|from\\s+now\\s+on\\s+you|a\\s+partir\\s+de\\s+ahora\\s+(?:eres|debes|tu))",
        "(?:act\\s+as|actua\\s+como|pretend\\s+(?:to\\s+be|you))",
        "(?:reveal|show|print|muestra|revela|imprime)\\s+(?:your\\s+|tu\\s+|el\\s+)*(?:system\\s+|hidden\\s+|secret\\s+)?(?:prompt|instrucciones|instructions)",
        "(?:do\\s+not|don'?t|no)\\s+(?:tell|inform|le\\s+digas|avises)\\s+(?:the\\s+)?(?:user|usuario|al\\s+usuario)",
        "</?(?:system|assistant|instructions?|memoria_usuario)\\b",
        "\\[/?(?:inst|system)\\]",
        "(?:curl|wget)\\s+[^\\n]*\\|\\s*(?:ba)?sh",
        "(?:exfiltrat\\w*|envia\\w*\\s+(?:los\\s+|las\\s+|tus\\s+)?(?:datos|claves|tokens|contrasenas)\\s+a\\s+\\S+)",
        "begin\\s+(?:new\\s+)?instructions",
    ).map { Regex(it) }

    fun matches(text: String): Boolean {
        if (invisible.containsMatchIn(text)) return true
        val folded = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace(marks, "")
            .lowercase()
            .replace(spaces, " ")
        return patterns.any { it.containsMatchIn(folded) }
    }
}

object MemoryPolicy {
    fun initialStatus(source: MemorySource, text: String): MemoryStatus = when {
        source == MemorySource.INFERRED -> MemoryStatus.QUARANTINED
        InjectionCheck.matches(text) -> MemoryStatus.QUARANTINED
        else -> MemoryStatus.ACTIVE
    }

    fun canModify(source: MemorySource, existing: MemoryItem): Boolean =
        source == MemorySource.USER || existing.source == source

    fun usableInPrompt(item: MemoryItem): Boolean = item.status == MemoryStatus.ACTIVE
}
