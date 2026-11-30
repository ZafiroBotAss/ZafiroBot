package com.dremarc.grokbot.data.routing

import com.dremarc.grokbot.data.freeai.FreeProviderStream
import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.model.Attachment
import com.dremarc.grokbot.domain.model.ChatException
import com.dremarc.grokbot.domain.model.ChatMessage
import com.dremarc.grokbot.domain.model.FreeProvider
import com.dremarc.grokbot.domain.model.StreamEvent
import com.dremarc.grokbot.domain.repository.AssistantRepository
import com.dremarc.grokbot.domain.routing.ChatRoute
import com.dremarc.grokbot.domain.routing.ChatRouter
import com.dremarc.grokbot.domain.routing.ResponseMarks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach

/**
 * Reemplaza al antiguo SwitchingAssistantRepository. Elige la IA con [ChatRouter]:
 * los proveedores gratis pasan al siguiente solo si fallan antes del primer texto;
 * al final responde Claude, como siempre.
 */
class RoutingAssistantRepository(
    private val anthropicApi: AssistantRepository,
    private val claudeCode: AssistantRepository,
    private val free: FreeProviderStream,
) : AssistantRepository {

    override fun streamReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> = flow {
        val route = ChatRouter.route(settings, history, attachments)
        if (route is ChatRoute.Free) {
            for (provider in route.providers) {
                if (tryFree(provider, settings, history, userText, attachments)) return@flow
            }
        }
        emitClaude(settings, history, userText, attachments)
    }

    /** True si el proveedor respondió con texto. Un error tras emitir texto se propaga. */
    private suspend fun FlowCollector<StreamEvent>.tryFree(
        provider: FreeProvider,
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Boolean {
        var emittedText = false
        var failed = false
        free.stream(provider, settings, history, userText, attachments)
            .onEach { if (it is StreamEvent.TextDelta) emittedText = true }
            .catch { e ->
                if (e !is ChatException || emittedText) throw e
                failed = true
            }
            .collect { emit(it) }
        if (failed || !emittedText) return false
        emit(StreamEvent.TextDelta(ResponseMarks.via(provider.label)))
        return true
    }

    private suspend fun FlowCollector<StreamEvent>.emitClaude(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ) {
        // Como antes: con API key va a la API; sin ella, o con Google, Claude Code.
        val upstream = if (settings.apiKey.isBlank() || settings.googleEnabled) claudeCode else anthropicApi
        var marked = false
        upstream.streamReply(settings, history, userText, attachments).collect { event ->
            if (settings.googleEnabled && !marked && event is StreamEvent.TextDelta) {
                marked = true
                emit(StreamEvent.TextDelta(ResponseMarks.GOOGLE_HEADER))
            }
            emit(event)
        }
    }
}
