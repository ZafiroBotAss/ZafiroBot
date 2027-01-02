package com.dremarc.zafiro.data.whatsapp.voice

import java.text.Normalizer

/** Órdenes de voz sobre los chats de WhatsApp (visibles y guardados en el teléfono). Sin IA. */
sealed interface WhatsAppVoiceCommand {
    /** «lee mis chats de WhatsApp». */
    data object ReadAll : WhatsAppVoiceCommand

    /** «qué me escribió X». [name] tal como se dijo («mi mamá»). */
    data class ReadFrom(val name: String) : WhatsAppVoiceCommand

    /** «cuántos mensajes tengo». */
    data object CountUnread : WhatsAppVoiceCommand

    /** «responde a X que …» a un chat que ya existe. [text] lo dijo el usuario. */
    data class ReplyTo(val name: String, val text: String) : WhatsAppVoiceCommand
}

/**
 * Frases puras (sin Android). «dile a X por WhatsApp que …» NO se reclama aquí: ya es un envío normal.
 * «lee mis mensajes» sin «WhatsApp» devuelve null (se confunde con SMS).
 */
object WhatsAppVoicePhrases {
    private const val OPEN = "(?:(?:por favor|oye|zafiro|hey|ok|puedes|podrias)[, ]+)*"

    private val READ_ALL = Regex(
        "^$OPEN(?:lee|leeme|leer|lee me)\\s+(?:mis |los |todos mis |todos los |las )?(?:chats|mensajes|conversaciones|whatsapps?)" +
            "\\s+(?:de|del|en|por)\\s+(?:mi\\s+)?whatsapp$",
    )
    private val READ_ALL_SHORT = Regex("^$OPEN(?:lee|leeme|leer|lee me)\\s+(?:mi |mis |el |los )?whatsapps?$")

    private val READ_FROM = Regex(
        "^$OPEN(?:que|qué)\\s+(?:me\\s+)?(?:escribio|dijo|mando|envio|ha escrito|ha dicho|ha mandado)\\s+(.+)$",
    )
    private val HAVE_FROM = Regex("^$OPEN(?:tengo|hay)\\s+(?:algun )?(?:mensajes?|whatsapps?)\\s+(?:nuevos? )?(?:de|desde)\\s+(.+)$")

    private val COUNT = Regex(
        "^$OPEN(?:(?:tengo|hay)\\s+(?:mensajes|whatsapps?)\\s+nuevos?\\s+(?:en|de)\\s+whatsapp|" +
            "(?:tengo|hay)\\s+(?:mensajes|whatsapps?)\\s+(?:en|de)\\s+whatsapp|" +
            "cuantos\\s+(?:mensajes|whatsapps?)(?: nuevos| de whatsapp| en whatsapp| sin leer)*\\s+tengo(?: en whatsapp| de whatsapp)?|" +
            "cuantos\\s+(?:mensajes|whatsapps?)\\s+(?:nuevos\\s+)?(?:hay|tengo)\\s+en\\s+whatsapp)$",
    )

    private val REPLY = Regex(
        "^$OPEN(?:responde|respondele|contesta|contestale)\\s+a\\s+(.+?)(?:\\s+por whatsapp)?\\s+que\\s+(.+)$",
    )

    private val OTHER_CHANNEL = Regex(
        "\\b(?:en|por|de|desde|via|a traves de)\\s+(?:el |la |mi |mis )?(?:correo|email|e-mail|mail|gmail|sms|telegram|instagram|" +
            "messenger|telefono|llamadas?|notas?|agenda|calendario)\\b",
    )
    private val TIME_TAIL = Regex("\\s+(?:hoy|ayer|ahora|hace un rato|esta manana|esta tarde|esta noche|anoche)$")
    private val TRAIL_WA = Regex("\\s+(?:por|en|de)\\s+whatsapp$")

    private const val MAX_NAME_WORDS = 5

    fun parse(text: String): WhatsAppVoiceCommand? {
        val original = text.trim().trimEnd('.', '!', '?', ',', ' ', '¿', '¡').trimStart('¿', '¡', ' ')
        if (original.isEmpty()) return null
        val f = fold(original)
        if (READ_ALL.matches(f) || READ_ALL_SHORT.matches(f)) return WhatsAppVoiceCommand.ReadAll
        if (COUNT.matches(f)) return WhatsAppVoiceCommand.CountUnread

        REPLY.matchEntire(f)?.let { m ->
            val name = original.slice(m.groups[1]!!.range).trim()
            val body = original.slice(m.groups[2]!!.range).trim()
            if (validName(name) && body.isNotEmpty()) return WhatsAppVoiceCommand.ReplyTo(name, body)
            return null
        }

        READ_FROM.matchEntire(f)?.let { m -> return from(original, f, m.groups[1]!!.range) }
        HAVE_FROM.matchEntire(f)?.let { m ->
            val name = f.slice(m.groups[1]!!.range).removeSuffix(" en whatsapp").removeSuffix(" de whatsapp").trim()
            if (name == "whatsapp" || name == "mis chats") return WhatsAppVoiceCommand.CountUnread
            return from(original, f, m.groups[1]!!.range)
        }
        return null
    }

    private fun from(original: String, f: String, range: IntRange): WhatsAppVoiceCommand? {
        var tail = f.slice(range).trim()
        if (OTHER_CHANNEL.containsMatchIn(tail) || OTHER_CHANNEL.containsMatchIn("de $tail")) return null
        var end = range.last + 1
        while (true) {
            val cut = TRAIL_WA.find(tail) ?: TIME_TAIL.find(tail) ?: break
            tail = tail.substring(0, cut.range.first)
            end = range.first + tail.length
        }
        val name = original.substring(range.first, end.coerceAtMost(original.length)).trim()
        return if (validName(name)) WhatsAppVoiceCommand.ReadFrom(name) else null
    }

    private fun validName(name: String): Boolean {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.isNotEmpty() && words.size <= MAX_NAME_WORDS && !OTHER_CHANNEL.containsMatchIn(fold(name))
    }

    /** Minúsculas sin acentos y con la MISMA longitud que el original, para cortar el texto por índices. */
    internal fun fold(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull() ?: c
            sb.append(if (c == 'ñ' || c == 'Ñ') 'n' else base.lowercaseChar())
        }
        return sb.toString()
    }
}
