package com.dremarc.zafiro.voice

import com.dremarc.zafiro.data.voice.SpeechText

/**
 * Lee la respuesta de la IA mientras llega y entrega frases completas para decirlas ya.
 * Solo dos casos se leen por partes: una única acción `reply` (la guardia siempre la deja pasar) o
 * texto llano. El texto llano se retiene hasta ver sus primeros [PROSE_HOLD] caracteres: si trae una
 * acción ("Listo. {…}") no se dice nada y se espera al final. Cualquier otra cosa (acciones, planes, vallas de código) espera al final, porque
 * hay que leerla entera y confirmarla.
 */
class ReplyStream {
    enum class Mode { UNDECIDED, PROSE, REPLY, WAIT }

    var mode = Mode.UNDECIDED
        private set

    private val raw = StringBuilder()
    private val text = StringBuilder()
    private var scan = 0
    private var closed = false
    private var cut = 0
    private var spokenChars = 0
    private var capped = false
    private var released = false

    /** Texto de la respuesta recibido hasta ahora, para mostrarlo en pantalla. */
    val shown: String get() = if ((mode == Mode.PROSE && released) || mode == Mode.REPLY) text.toString() else ""

    /** Posición en [shown] tras la última frase entregada. */
    val taken: Int get() = cut

    /** Ya se entregó al menos una frase. */
    var spoke = false
        private set

    /** Lo dicho hasta ahora, por si la respuesta termina rota. */
    val spokenText = StringBuilder()

    fun feed(delta: String): List<String> {
        if (delta.isEmpty() || mode == Mode.WAIT) return emptyList()
        val wasProse = mode == Mode.PROSE
        raw.append(delta)
        if (mode == Mode.UNDECIDED) decide()
        when (mode) {
            Mode.PROSE -> if (wasProse) text.append(delta)
            Mode.REPLY -> decode()
            else -> return emptyList()
        }
        return take(final = closed)
    }

    /** La respuesta terminó: lo que queda por decir (sin la marca "_vía…_" del enrutador). */
    fun finish(): List<String> {
        if (mode != Mode.PROSE && mode != Mode.REPLY) return emptyList()
        if (mode == Mode.PROSE) {
            val tail = text.substring(cut)
            val clean = AiActionParser.VIA_MARK.replace(tail, "")
            text.setLength(cut)
            text.append(clean)
        }
        return take(final = true)
    }

    private fun decide() {
        val start = raw.indexOfFirst { !it.isWhitespace() }
        if (start < 0) return
        when (raw[start]) {
            '{' -> {
                val compact = StringBuilder()
                var i = start
                while (i < raw.length && compact.length < REPLY_PREFIX.length) {
                    if (!raw[i].isWhitespace()) compact.append(raw[i])
                    i++
                }
                if (!REPLY_PREFIX.startsWith(compact)) {
                    mode = Mode.WAIT
                } else if (compact.length == REPLY_PREFIX.length) {
                    mode = Mode.REPLY
                    scan = i
                }
            }
            '`', '[' -> mode = Mode.WAIT
            else -> {
                mode = Mode.PROSE
                text.append(raw, start, raw.length)
            }
        }
    }

    private fun decode() {
        var i = scan
        while (i < raw.length && !closed) {
            val c = raw[i]
            if (c == '"') {
                closed = true
                i++
                break
            }
            if (c != '\\') {
                text.append(c)
                i++
                continue
            }
            if (i + 1 >= raw.length) break
            when (val e = raw[i + 1]) {
                'n' -> text.append('\n')
                't', 'r' -> text.append(' ')
                'b', 'f' -> Unit
                'u' -> {
                    if (i + 6 > raw.length) break
                    raw.substring(i + 2, i + 6).toIntOrNull(16)?.let { text.append(it.toChar()) }
                    i += 6
                    continue
                }
                else -> text.append(e)
            }
            i += 2
        }
        scan = i
    }

    private fun take(final: Boolean): List<String> {
        if (capped) return emptyList()
        if (mode == Mode.PROSE && !released) {
            val head = text.substring(0, minOf(text.length, PROSE_HOLD))
            if (head.contains('{') || head.contains('`')) {
                mode = Mode.WAIT
                return emptyList()
            }
            if (!final && text.length < PROSE_HOLD) return emptyList()
            released = true
        }
        val out = ArrayList<String>(2)
        while (cut < text.length) {
            var end = SpeechText.sentenceEnd(text, cut, final)
            if (end < 0) {
                if (!final) break
                end = text.length
            }
            val sentence = text.substring(cut, end)
            cut = end
            // Texto llano que de pronto trae JSON o código: se deja de leer y se espera al final.
            if (mode == Mode.PROSE && (sentence.contains('{') || sentence.contains('`'))) {
                mode = Mode.WAIT
                break
            }
            val spoken = AiActionParser.speakable(sentence)
            if (spoken.isEmpty()) continue
            if (spokenChars + spoken.length > AiActionParser.MAX_REPLY_CHARS) {
                capped = true
                break
            }
            spokenChars += spoken.length + 1
            if (spokenText.isNotEmpty()) spokenText.append(' ')
            spokenText.append(spoken)
            out += spoken
        }
        if (out.isNotEmpty()) spoke = true
        return out
    }

    private companion object {
        /** Caracteres de texto llano que se miran antes de empezar a hablar. */
        const val PROSE_HOLD = 200
        const val REPLY_PREFIX = "{\"action\":\"reply\",\"args\":{\"text\":\""
    }
}
