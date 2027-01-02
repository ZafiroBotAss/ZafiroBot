package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.data.localai.Capabilities
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.phonecontext.PhoneSnapshot
import com.dremarc.zafiro.vault.NoteRecall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

class LocalNotesStream(
    private val inner: FreeProviderStream,
    private val phone: suspend (String, String) -> PhoneSnapshot = { _, _ -> PhoneSnapshot.EMPTY },
    /**
     * Bloque `<datos_whatsapp>` con los mensajes guardados que necesita la pregunta, o null (interruptor apagado,
     * pregunta ajena). Solo se consulta en la rama LOCAL y nunca entra en systemPrompt ni en el historial.
     */
    private val whatsapp: suspend (String) -> String? = { null },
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
            val messages = runCatching { whatsapp(userText) }.getOrNull()?.takeIf { it.isNotBlank() }
            var system = settings.systemPrompt
            if (notes.active) system = system.replace(memoryBlock, "")
            if (data.text.isNotEmpty()) system = system.replace(phoneBlock, "").trim() + "\n\n" + data.text
            val effective = settings.copy(systemPrompt = system.trim())
            val text = listOf(notes.block, messages.orEmpty(), userText).filter { it.isNotEmpty() }.joinToString("\n\n")
            var answered = false
            try {
                inner.stream(provider, effective, history, text, attachments).collect {
                    if (it is StreamEvent.TextDelta && it.text.isNotEmpty()) answered = true
                    emit(it)
                }
            } catch (e: ChatException) {
                // Con mensajes de WhatsApp en el texto no se deja que otra IA (de internet) conteste: se avisa y se para.
                if (messages == null || answered) throw e
            }
            if (messages != null && !answered) {
                emit(StreamEvent.TextDelta(tr("No pude leer tus mensajes con la IA del teléfono. No los mando a ninguna otra IA.")))
                return@flow
            }
            if (answered && messages != null) emit(StreamEvent.TextDelta(ResponseMarks.WHATSAPP))
            if (answered && notes.block.isNotEmpty()) emit(StreamEvent.TextDelta(ResponseMarks.NOTES))
            if (answered && data.personal) emit(StreamEvent.TextDelta(ResponseMarks.PHONE))
        }
    }

    private companion object {
        val memoryBlock = Regex("(?s)\\n*<memoria_usuario\\b.*?</memoria_usuario>")
        val phoneBlock = Regex("(?s)\\n*<datos_telefono\\b.*?</datos_telefono>")
    }
}
