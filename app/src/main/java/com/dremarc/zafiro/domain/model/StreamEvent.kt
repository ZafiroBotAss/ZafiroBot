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
}
