package com.dremarc.zafiro.domain.model

/** Tokens de una respuesta, según lo que informa cada servicio. */
data class TokenUsage(
    /** "Claude" o el nombre del proveedor externo. */
    val source: String,
    val model: String,
    /** Entrada sin contar la caché. */
    val input: Long,
    val output: Long,
    val cacheRead: Long = 0,
    val cacheWrite: Long = 0,
    /** Costo equivalente en API que calcula Claude Code; null si el servicio no lo da. */
    val costUsd: Double? = null,
) {
    val totalInput: Long get() = input + cacheRead + cacheWrite
    val total: Long get() = totalInput + output
}

/** Ventana de límite del plan de Claude. [utilization] entre 0 y 1; [resetsAt] en segundos Unix. */
data class PlanLimit(val window: String, val utilization: Double?, val resetsAt: Long?)

/** Modelos de Claude que se ofrecen en el selector. */
enum class ClaudeModel(val id: String, val label: String, val hint: String) {
    FABLE("claude-fable-5-2", "Fable 5.2", "El más capaz; gasta más de tu límite"),
    OPUS("claude-opus-5-5", "Opus 5.5", "Para tareas complejas"),
    SONNET("claude-sonnet-5-5", "Sonnet 5.5", "Equilibrado para el día a día"),
    HAIKU("claude-haiku-5-5", "Haiku 5.5", "Rápido y ligero"),
}

/** Nombre corto de un modelo; los de otros servicios se muestran sin el prefijo del autor. */
fun modelLabel(id: String): String = ClaudeModel.values().firstOrNull { id.startsWith(it.id) }?.label ?: id.substringAfterLast('/')
