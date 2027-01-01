package com.dremarc.zafiro.domain.welcome

/**
 * Instrucciones solo para Qwen local. El chat añade [forState] al prompt del sistema; LocalPrompt las
 * coloca en lugar de la frase «Si preguntan qué puedes hacer…». Las demás IA nunca lo ven: [stripFrom].
 * No usa las etiquetas `<datos_telefono>` ni `<memoria_usuario>`.
 */
object QwenGuide {
    const val OPEN = "<guia_bienvenida>"
    const val CLOSE = "</guia_bienvenida>"
    private val blockRegex = Regex("(?s)\\s*<guia_bienvenida>.*?</guia_bienvenida>")

    /** Texto del bloque con el siguiente paso; "" si [next] es null (guía no activa). */
    fun block(next: NextStep?): String {
        if (next == null) return ""
        return "Esta persona es nueva en Zafiro. Trátala de tú, con palabras fáciles.\n" +
            "Si pide ayuda o no sabe qué hacer, dile solo esto: ${next.text}\n" +
            "Lo que Zafiro hace y cómo se pide:\n" +
            "- Clima, dólar y feriados: pestaña Radar.\n" +
            "- Alarma, temporizador o música: tocar «Hablar con Zafiro» y decirlo.\n" +
            "- Recordatorio: decir «recuérdame» y qué cosa.\n" +
            "- Abrir una app: escribir «abre» y el nombre.\n" +
            "- Llamar: escribir «llama a» y el nombre. Zafiro pregunta antes.\n" +
            "Tú explicas cómo pedirlo. No digas que ya lo hiciste.\n" +
            "Si preguntan por algo que no está aquí, di: «No sé si puedo hacer eso».\n" +
            "Si es otra pregunta, respóndela normal. Máximo dos frases."
    }

    fun wrap(text: String): String = if (text.isBlank()) "" else "$OPEN\n$text\n$CLOSE"

    /** Bloque listo para añadir al prompt, o "" si la lista no está visible. */
    fun forState(state: WelcomeState): String = if (state.visible) wrap(block(WelcomeTexts.nextStep(state.next))) else ""

    /** Contenido del bloque dentro de [prompt], sin etiquetas; null si no hay. */
    fun extract(prompt: String): String? = Regex("(?s)<guia_bienvenida>(.*?)</guia_bienvenida>").find(prompt)?.groupValues?.get(1)?.trim()?.ifEmpty { null }

    /** Quita el bloque: para todo proveedor que no sea Qwen local. */
    fun stripFrom(prompt: String): String = if (OPEN in prompt) blockRegex.replace(prompt, "").trim() else prompt
}
