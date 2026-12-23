package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.vault.NoteRecall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class LocalNotesStream(
    private val inner: FreeProviderStream,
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
        return flow {
            val notes = recall(userText)
            val effective = if (notes.active) {
                settings.copy(systemPrompt = settings.systemPrompt.replace(memoryBlock, "").trim())
            } else {
                settings
            }
            val text = if (notes.block.isEmpty()) userText else "${notes.block}\n\n$userText"
            var answered = false
            inner.stream(provider, effective, history, text, attachments).collect {
                if (it is StreamEvent.TextDelta && it.text.isNotEmpty()) answered = true
                emit(it)
            }
            if (answered && notes.block.isNotEmpty()) emit(StreamEvent.TextDelta(ResponseMarks.NOTES))
        }
    }

    private companion object {
        val memoryBlock = Regex("(?s)\\n*<memoria_usuario\\b.*?</memoria_usuario>")
    }
}
