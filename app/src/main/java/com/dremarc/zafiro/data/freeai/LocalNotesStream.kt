package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.data.localai.Capabilities
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.phonecontext.PhoneSnapshot
import com.dremarc.zafiro.vault.NoteRecall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

class LocalNotesStream(
    private val inner: FreeProviderStream,
    private val phone: suspend (String, String) -> PhoneSnapshot = { _, _ -> PhoneSnapshot.EMPTY },
    private val recall: suspend (String) -> NoteRecall,
) : FreeProviderStream {
    override fun stream(
        provider: ChatProvider,
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> {
        if (provider != FreeProvider.LOCAL) return inner.stream(provider, settings, history, userText, attachments)
        val fixed = if (attachments.isEmpty()) Capabilities.reply(userText) else null
        if (fixed != null) return flowOf(StreamEvent.TextDelta(fixed))
        return flow {
            val notes = recall(userText)
            val previous = history.lastOrNull { it.role == Role.USER }?.text.orEmpty()
            val data = phone(userText, previous)
            var system = settings.systemPrompt
            if (notes.active) system = system.replace(memoryBlock, "")
            if (data.text.isNotEmpty()) system = system.replace(phoneBlock, "").trim() + "\n\n" + data.text
            val effective = settings.copy(systemPrompt = system.trim())
            val text = if (notes.block.isEmpty()) userText else "${notes.block}\n\n$userText"
            var answered = false
            inner.stream(provider, effective, history, text, attachments).collect {
                if (it is StreamEvent.TextDelta && it.text.isNotEmpty()) answered = true
                emit(it)
            }
            if (answered && notes.block.isNotEmpty()) emit(StreamEvent.TextDelta(ResponseMarks.NOTES))
            if (answered && data.personal) emit(StreamEvent.TextDelta(ResponseMarks.PHONE))
        }
    }

    private companion object {
        val memoryBlock = Regex("(?s)\\n*<memoria_usuario\\b.*?</memoria_usuario>")
        val phoneBlock = Regex("(?s)\\n*<datos_telefono\\b.*?</datos_telefono>")
    }
}
