package com.dremarc.zafiro.domain.model

/** Incremental output of a streamed assistant reply. */
sealed interface StreamEvent {
    /** A chunk of answer text, appended in order. */
    data class TextDelta(val text: String) : StreamEvent

    /** The complete list of web sources found so far (replaces the previous list). */
    data class Sources(val sources: List<WebSource>) : StreamEvent

    /** Tokens consumidos por la respuesta; llega al final. */
    data class Usage(val usage: TokenUsage) : StreamEvent

    /** Límites del plan de Claude que informa Claude Code. */
    data class Limits(val limits: List<PlanLimit>) : StreamEvent

    /** Motor que está respondiendo ahora ("Claude", "Groq"…). */
    data class Engine(val name: String) : StreamEvent

    /** Lo que hace el motor mientras no hay texto: razonar, buscar o usar una herramienta. */
    data class Activity(val kind: ActivityKind, val detail: String? = null, val chars: Int = 0) : StreamEvent
}

enum class ActivityKind { REASONING, SEARCH, TOOL }
