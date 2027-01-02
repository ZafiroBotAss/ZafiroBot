package com.dremarc.zafiro.data.whatsapp.voice

import com.dremarc.zafiro.data.whatsapp.WaChat
import com.dremarc.zafiro.data.whatsapp.WaMessage
import com.dremarc.zafiro.data.whatsapp.WhatsAppController
import com.dremarc.zafiro.data.whatsapp.store.NEAR_MS
import com.dremarc.zafiro.data.whatsapp.store.StoredMessage
import com.dremarc.zafiro.data.whatsapp.store.normKey
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.voice.NameResolver
import java.text.Normalizer

/**
 * Foto de solo lectura de WhatsApp: los chats visibles ([chats], en memoria) más los mensajes entrantes
 * guardados en el teléfono ([stored], máximo 7 días). El lector los une sin repetir.
 */
data class WhatsAppVoiceSnapshot(
    val enabled: Boolean,
    val hasAccess: Boolean,
    val chats: List<WaChat>,
    val stored: List<StoredMessage> = emptyList(),
)

/** Toma la foto actual. Lee el almacén cifrado (la primera vez toca el disco): llamar fuera del hilo principal. */
fun WhatsAppController.voiceSnapshot(): WhatsAppVoiceSnapshot {
    val on = state.value.enabled
    return WhatsAppVoiceSnapshot(on, hasAccess(), state.value.chats, if (on) store.snapshot() else emptyList())
}

/**
 * Respuesta de voz. [isPrivate] siempre true: lleva mensajes de otras personas, no va a voces en la nube
 * sin «Contenido privado en la nube». [reply] solo en [WhatsAppVoiceCommand.ReplyTo] con chat encontrado.
 */
data class WhatsAppVoiceAnswer(
    val spoken: String,
    val isPrivate: Boolean = true,
    val reply: WhatsAppReplyPlan? = null,
    /** Nombres de chat entre los que elegir si hubo más de uno. */
    val options: List<String> = emptyList(),
)

/**
 * Respuesta preparada, NO enviada. El integrador abre el chat con el texto escrito (mismo camino que
 * `SendMessage(channel = WHATSAPP, contact = chatTitle, text = text)`) y el usuario pulsa Enviar.
 */
data class WhatsAppReplyPlan(val chatTitle: String, val isGroup: Boolean, val text: String)

/** Lee los chats de las notificaciones en voz alta. El texto de los mensajes es dato: nunca se interpreta. */
object WhatsAppVoiceReader {
    const val MAX_CHATS = 5
    const val MAX_MESSAGES = 3
    const val MAX_MESSAGE_CHARS = 160

    fun answer(command: WhatsAppVoiceCommand, snapshot: WhatsAppVoiceSnapshot): WhatsAppVoiceAnswer {
        blocked(snapshot)?.let { return WhatsAppVoiceAnswer(it) }
        val chats = merged(snapshot)
        return when (command) {
            WhatsAppVoiceCommand.ReadAll -> readAll(chats)
            WhatsAppVoiceCommand.CountUnread -> count(chats)
            is WhatsAppVoiceCommand.ReadFrom -> withChat(command.name, chats) { chat ->
                WhatsAppVoiceAnswer(describe(chat, MAX_MESSAGES) + " " + LIMIT())
            }
            is WhatsAppVoiceCommand.ReplyTo -> withChat(command.name, chats) { chat ->
                if (command.text.isBlank()) WhatsAppVoiceAnswer(tr("¿Qué quieres responderle a {0}?", chat.title))
                else WhatsAppVoiceAnswer(
                    tr("Respuesta para {0} preparada en WhatsApp. Pulsa enviar tú.", chat.title),
                    reply = WhatsAppReplyPlan(chat.title, chat.isGroup, command.text.trim()),
                )
            }
        }
    }

    private fun LIMIT() = tr("Solo puedo leer lo que me llegó desde que activaste esto, no los chats viejos.")

    /**
     * Chats visibles + mensajes guardados, sin repetir. Un mensaje guardado ya visible (mismo chat, autor y texto,
     * hora casi igual) no cuenta dos veces. Los chats solo guardados no tienen respuesta rápida.
     */
    internal fun merged(snapshot: WhatsAppVoiceSnapshot): List<WaChat> {
        val byChat = snapshot.stored.groupBy { normKey(it.chat) }
        val used = mutableSetOf<String>()
        val live = snapshot.chats.map { chat ->
            val key = normKey(chat.title)
            used += key
            val extra = byChat[key].orEmpty().filter { s ->
                chat.messages.none { m -> m.sender != null && sameAs(m, s) }
            }.map { WaMessage(it.sender, it.text, it.at) }
            if (extra.isEmpty()) chat else chat.copy(messages = (chat.messages + extra).sortedBy { it.at })
        }
        val onlyStored = byChat.filterKeys { it !in used }.values.map { list ->
            val last = list.last()
            WaChat("stored:${last.chat}", last.chat, last.group, list.map { WaMessage(it.sender, it.text, it.at) }, canReply = false)
        }
        return live + onlyStored
    }

    private fun sameAs(m: WaMessage, s: StoredMessage): Boolean =
        normKey(m.sender.orEmpty()) == normKey(s.sender) && normKey(m.text) == normKey(s.text) &&
            kotlin.math.abs(m.at - s.at) <= NEAR_MS

    private fun blocked(s: WhatsAppVoiceSnapshot): String? = when {
        !s.enabled -> tr("La lectura de WhatsApp está apagada. Actívala en Inicio, Más cosas, WhatsApp.")
        !s.hasAccess -> tr("Falta el acceso a notificaciones. Actívalo en Inicio, Más cosas, WhatsApp, Dar acceso a notificaciones.")
        else -> null
    }

    private fun incoming(chat: WaChat): Int = chat.messages.count { it.sender != null }

    private fun countText(n: Int): String =
        if (n == 1) tr("1 mensaje") else tr("{0} mensajes", n)

    private fun readAll(chats: List<WaChat>): WhatsAppVoiceAnswer {
        if (chats.isEmpty()) return WhatsAppVoiceAnswer(tr("Todavía no he guardado mensajes de WhatsApp.") + " " + LIMIT())
        val sorted = chats.sortedByDescending { it.lastAt }
        val shown = sorted.take(MAX_CHATS)
        val parts = shown.map { describe(it, MAX_MESSAGES) }.toMutableList()
        val extra = sorted.size - shown.size
        if (extra > 0) parts += if (extra == 1) tr("y 1 chat más.") else tr("y {0} chats más.", extra)
        return WhatsAppVoiceAnswer(parts.joinToString(" ") + " " + LIMIT())
    }

    private fun count(chats: List<WaChat>): WhatsAppVoiceAnswer {
        val total = chats.sumOf { incoming(it) }
        val withMessages = chats.count { incoming(it) > 0 }
        val head = when {
            total == 0 -> tr("No hay mensajes de WhatsApp guardados.")
            withMessages == 1 -> tr("Tienes {0} en 1 chat.", countText(total))
            else -> tr("Tienes {0} en {1} chats.", countText(total), withMessages)
        }
        return WhatsAppVoiceAnswer(head + " " + LIMIT())
    }

    private fun describe(chat: WaChat, maxMessages: Int): String {
        val last = chat.messages.takeLast(maxMessages)
        val lines = last.joinToString(" ") { line(chat, it) }
        return tr("{0}, {1}.", chat.title, countText(incoming(chat))) + if (lines.isBlank()) "" else " $lines"
    }

    private fun line(chat: WaChat, m: WaMessage): String {
        if (m.sender == null) return tr("Tú: {0}", clip(m.text))
        val who = if (chat.isGroup) m.sender else chat.title
        return tr("{0} dice: {1}", who, clip(m.text))
    }

    /** Una línea, sin saltos, con tope. Solo texto: nunca se analiza como orden. */
    internal fun clip(text: String): String {
        val one = text.replace(Regex("\\s+"), " ").trim()
        return if (one.length <= MAX_MESSAGE_CHARS) one else one.take(MAX_MESSAGE_CHARS - 1).trimEnd() + "…"
    }

    private fun withChat(name: String, chats: List<WaChat>, found: (WaChat) -> WhatsAppVoiceAnswer): WhatsAppVoiceAnswer {
        return when (val m = match(name, chats)) {
            is Match.One -> found(m.chat)
            is Match.Many -> WhatsAppVoiceAnswer(
                tr("Hay varios chats que coinciden con {0}: {1}. Dime cuál.", name, m.chats.joinToString(", ") { it.title }),
                options = m.chats.map { it.title },
            )
            Match.None -> WhatsAppVoiceAnswer(tr("No encuentro un chat de {0} entre los mensajes guardados.", name) + " " + LIMIT())
        }
    }

    internal sealed interface Match {
        data class One(val chat: WaChat) : Match
        data class Many(val chats: List<WaChat>) : Match
        data object None : Match
    }

    private val LEADING = Regex("^(?:mi|mis|el|la|los|las|tu|su)\\s+")

    private fun norm(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9ñ ]"), " ")
            .replace(Regex("\\s+"), " ").trim()

    internal fun match(name: String, chats: List<WaChat>): Match {
        val wanted = norm(name).replace(LEADING, "").trim()
        if (wanted.isEmpty() || chats.isEmpty()) return Match.None
        val titles = chats.map { it to norm(it.title) }
        val exact = titles.filter { it.second == wanted }.map { it.first }
        if (exact.size == 1) return Match.One(exact[0])
        val words = wanted.split(' ')
        val contains = titles.filter { (_, t) ->
            t.contains(wanted) || words.all { w -> t.split(' ').any { it.startsWith(w) } }
        }.map { it.first }
        if (contains.size == 1) return Match.One(contains[0])
        if (contains.size > 1) return Match.Many(contains.take(NameResolver.MAX_DOUBT))
        val candidates = chats.map { NameResolver.Candidate(it.title) }.distinctBy { it.name }
        return when (val r = NameResolver.resolve(name.trim().replace(LEADING, ""), candidates, byFirstName = true)) {
            is NameResolver.Resolution.Sure -> chats.firstOrNull { it.title == r.name }?.let { Match.One(it) } ?: Match.None
            is NameResolver.Resolution.Doubt -> {
                val found = r.names.mapNotNull { n -> chats.firstOrNull { it.title == n } }
                if (found.isEmpty()) Match.None else Match.Many(found)
            }
            NameResolver.Resolution.None -> Match.None
        }
    }
}
