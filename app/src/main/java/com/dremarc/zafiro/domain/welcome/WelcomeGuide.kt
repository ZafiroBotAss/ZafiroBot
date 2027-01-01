package com.dremarc.zafiro.domain.welcome

/**
 * Instrucciones que guían a Zafiro (Qwen en el teléfono, y cualquier otra IA del chat) mientras la
 * persona es nueva. Es el único sitio donde se escriben: cámbialas aquí.
 *
 * - Solo existen mientras la lista de bienvenida esté visible; luego no se añade nada.
 * - Son cortas a propósito: Qwen local tiene muy poco espacio (ver LocalPrompt.MAX_INPUT_CHARS).
 * - No usan las etiquetas `<datos_telefono>` ni `<memoria_usuario>`, que el chat local quita.
 * - Son instrucciones de la app, no texto de la persona: nunca llevan datos suyos.
 */
object WelcomeGuide {
    const val OPEN = "<guia_bienvenida>"
    const val CLOSE = "</guia_bienvenida>"

    /** Borrador de texto. `%s` se reemplaza por las tareas que faltan. */
    private const val TEMPLATE = "Es una persona nueva en Zafiro. Si saluda o no sabe qué hacer, " +
        "dile en una o dos frases qué vamos a hacer juntos: %s. " +
        "Anímala a empezar por la primera. No lo repitas si ya lo hizo."

    /** Texto para añadir al prompt del sistema, o "" si no hay nada que guiar. */
    fun rule(state: WelcomeState): String {
        if (!state.visible) return ""
        val steps = state.pending.joinToString("; ") { "${WelcomeTexts.title(it)} (${WelcomeTexts.detail(it)})" }
        return "$OPEN\n${TEMPLATE.format(steps)}\n$CLOSE"
    }
}
