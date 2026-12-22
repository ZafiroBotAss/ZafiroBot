package com.dremarc.zafiro.voice

/** Trozo de texto en pantalla ([start], [end]) que corresponde a una parte hablada de [spoken] letras. */
data class RevealSpan(val start: Int, val end: Int, val spoken: Int)

/** Texto al ritmo de la voz: cuánto de la respuesta mostrar según lo que ya suena. Sin Android. */
object SpeechReveal {
    /** Reparte el texto en pantalla entre [from] y [to] según el largo hablado de cada parte. */
    fun spans(from: Int, to: Int, parts: List<String>): List<RevealSpan> {
        val total = parts.sumOf { it.length }
        if (parts.isEmpty()) return emptyList()
        val width = (to - from).coerceAtLeast(0)
        var said = 0
        return parts.mapIndexed { index, part ->
            val start = from + if (total == 0) 0 else (width.toLong() * said / total).toInt()
            said += part.length
            val end = if (index == parts.lastIndex) to else from + if (total == 0) 0 else (width.toLong() * said / total).toInt()
            RevealSpan(start, maxOf(start, end), part.length)
        }
    }

    /** Hasta dónde mostrar cuando la voz llegó a la letra [spokenEnd] de la parte: siempre hasta el final de una palabra. */
    fun at(span: RevealSpan, spokenEnd: Int, text: CharSequence): Int {
        val end = minOf(span.end, text.length)
        if (span.spoken <= 0) return end
        if (spokenEnd <= 0) return span.start.coerceIn(0, end)
        var i = span.start + ((span.end - span.start).toLong() * spokenEnd.coerceIn(0, span.spoken) / span.spoken).toInt()
        while (i < end && !text[i].isWhitespace()) i++
        return i.coerceIn(0, end)
    }

    /** Lo que se ve: entero si ya no habla o si la sincronía está apagada. */
    fun visible(reply: String, shown: Int, speaking: Boolean): String =
        if (!speaking || shown >= reply.length) reply else reply.substring(0, shown.coerceAtLeast(0)).trimEnd()
}
