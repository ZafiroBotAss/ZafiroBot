package com.dremarc.zafiro.data.localai

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.tasks.TASK_RULE
import com.dremarc.zafiro.domain.whatsapp.WHATSAPP_RULE

data class LocalRequest(val system: String, val history: List<ChatMessage>, val attachments: List<Attachment>)

object LocalPrompt {
    const val SHORT = "Eres Zafiro, un asistente en el teléfono. Responde breve y claro, en el idioma del usuario. " +
        "Si no sabes algo, dilo."
    const val MAX_REPLY_TOKENS = 512
    const val MAX_SYSTEM_CHARS = 5000
    const val MAX_INPUT_CHARS = 4500
    const val MAX_FILE_CHARS = 2500

    fun system(prompt: String): String = prompt
        .replace(AppSettings.DEFAULT_SYSTEM_PROMPT, SHORT)
        .replace(WHATSAPP_RULE, "")
        .replace(TASK_RULE, "")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
        .take(MAX_SYSTEM_CHARS)

    fun fit(prompt: String, history: List<ChatMessage>, userText: String, attachments: List<Attachment>): LocalRequest {
        val system = system(prompt)
        var room = MAX_FILE_CHARS
        val files = attachments.map {
            if (it !is Attachment.Text) return@map it
            val content = it.content.take(room)
            room -= content.length
            it.copy(content = content)
        }
        var left = MAX_INPUT_CHARS - system.length - userText.length - (MAX_FILE_CHARS - room)
        val kept = ArrayDeque<ChatMessage>()
        for (message in history.asReversed()) {
            left -= message.text.length
            if (left < 0) break
            kept.addFirst(message)
        }
        return LocalRequest(system, kept.toList(), files)
    }
}
