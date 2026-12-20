package com.dremarc.zafiro.domain.messaging

import java.text.Normalizer

sealed interface ParsedMessage {
    data class Ready(val recipientId: String, val recipientName: String?, val text: String) : ParsedMessage
    data class UnknownRecipient(val name: String) : ParsedMessage
    data object Empty : ParsedMessage
    data object NoDefaultRecipient : ParsedMessage
}

object ContactBook {
    fun parse(raw: String): Map<String, String> = raw.lineSequence()
        .mapNotNull { line ->
            val index = line.indexOf('=')
            if (index <= 0) return@mapNotNull null
            val name = line.substring(0, index).trim()
            val id = line.substring(index + 1).trim()
            if (name.isEmpty() || id.isEmpty()) null else name to id
        }
        .toMap(LinkedHashMap())

    fun encode(contacts: Map<String, String>): String =
        contacts.entries.joinToString("\n") { "${it.key}=${it.value}" }
}

class MessageCommandParser(
    contacts: Map<String, String>,
    private val defaultRecipientId: String,
) {
    private val byName: Map<String, Pair<String, String>> =
        contacts.entries.associate { normalize(it.key) to (it.key to it.value) }

    fun parse(input: String): ParsedMessage {
        val full = input.trim()
        if (full.isEmpty()) return ParsedMessage.Empty
        val match = COMMAND.matchEntire(full)
        if (match != null) {
            val name = match.groupValues[1].trim()
            val body = match.groupValues[2].trim()
            if (body.isEmpty()) return ParsedMessage.Empty
            val known = byName[normalize(name)]
            return when {
                known != null -> ParsedMessage.Ready(known.second, known.first, body)
                RAW_CHAT_ID.matches(name) -> ParsedMessage.Ready(name, null, body)
                else -> ParsedMessage.UnknownRecipient(name)
            }
        }
        if (COMMAND_PREFIX.containsMatchIn(full)) return ParsedMessage.Empty
        if (defaultRecipientId.isBlank()) return ParsedMessage.NoDefaultRecipient
        return ParsedMessage.Ready(defaultRecipientId.trim(), null, full)
    }

    private companion object {
        val OPTIONS = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        const val SEPARATOR = """(?:\s*[:,]\s*(?:que\s+)?|\s+que\s+)"""
        const val VERBS = "dile|díle|mándale|mandale|escríbele|escribele|enviar|envía|envia|enviale|envíale|mandar|manda|escribe"
        const val PREFIX = """(?:$VERBS)\s+(?:un\s+mensaje(?:\s+de\s+texto)?\s+)?(?:a|al)\s+"""
        val COMMAND = Regex("""^$PREFIX(.+?)$SEPARATOR(.+)$""", OPTIONS)
        val COMMAND_PREFIX = Regex("""^$PREFIX\S""", OPTIONS)
        val RAW_CHAT_ID = Regex("""-?\d{5,}|@\w{5,}""")

        fun normalize(value: String): String =
            Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace(Regex("\\s+"), " ")
    }
}
