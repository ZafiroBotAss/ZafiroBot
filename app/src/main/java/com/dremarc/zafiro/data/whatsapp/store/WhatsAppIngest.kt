package com.dremarc.zafiro.data.whatsapp.store

import com.dremarc.zafiro.data.whatsapp.WaChat

/** Qué se guarda de una notificación. Función pura: el texto de los mensajes es dato, nunca orden. */
object WhatsAppIngest {
    private val SUMMARY = Regex(
        """^\d+\s+(?:(?:nuevos?|new|novos?|novas?|nouveaux)\s+)?(?:mensajes?|messages?|mensagens?|mensagem|messaggi)""" +
            """(?:\s+(?:nuevos?|new|novos?|novas?))?(?:\s+(?:de|from|em|da|de la)\s+\d+\s+\p{L}+)?$""",
        RegexOption.IGNORE_CASE,
    )

    /** «3 mensajes nuevos», «2 new messages from 2 chats»: resúmenes del grupo de avisos, no mensajes. */
    fun isSummaryLine(text: String): Boolean = SUMMARY.matches(text.trim().trimEnd('.', '!'))

    /**
     * Mensajes entrantes para guardar: se ignoran los propios (sender null), los vacíos y los resúmenes.
     * Los avisos generales de la app (título «WhatsApp») no son un chat.
     */
    fun incoming(chat: WaChat): List<StoredMessage> {
        if (chat.title.isBlank() || chat.title.trim().equals("whatsapp", ignoreCase = true)) return emptyList()
        return chat.messages.mapNotNull { m ->
            val sender = m.sender ?: return@mapNotNull null
            if (m.text.isBlank() || isSummaryLine(m.text)) return@mapNotNull null
            StoredMessage(chat.title, sender, m.text, m.at, chat.isGroup)
        }
    }
}
