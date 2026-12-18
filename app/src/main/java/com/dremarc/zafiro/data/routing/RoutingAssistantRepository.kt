package com.dremarc.zafiro.data.routing

import com.dremarc.zafiro.data.freeai.FreeProviderStream
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.routing.ChatRoute
import com.dremarc.zafiro.domain.routing.ChatRouter
import com.dremarc.zafiro.domain.routing.ResponseMarks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import com.dremarc.zafiro.domain.model.AppError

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
        var freeError: ChatException? = null
        if (route is ChatRoute.Free) {
            for (provider in route.providers) {
                val failure = Failure()
                if (tryFree(provider, route.strict, settings, history, userText, attachments, failure)) return@flow
                failure.error?.let { freeError = it }
            }
        }
        try {
            emitClaude(settings, history, userText, attachments)
        } catch (e: ChatException) {
            // Sin Claude configurado, el fallo útil es el del proveedor externo, no "falta la API key".
            val unusable = e.error === AppError.MissingApiKey || e.error === AppError.LinuxMissing
            throw if (unusable) freeError ?: e else e
        }
    }

    private class Failure(var error: ChatException? = null)

    /** True si el proveedor respondió con texto. Un error tras emitir texto se propaga. */
    private suspend fun FlowCollector<StreamEvent>.tryFree(
        provider: FreeProvider,
        strict: Boolean,
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
        failure: Failure,
    ): Boolean {
        var emittedText = false
        var failed = false
        free.stream(provider, settings, history, userText, attachments)
            .onEach { if (it is StreamEvent.TextDelta) emittedText = true }
            .catch { e ->
                if (e !is ChatException || emittedText || strict) throw e
                failed = true
                failure.error = e as ChatException
            }
            .collect { emit(it) }
        if (strict && !emittedText) throw ChatException(AppError.Server("respuesta vacía"))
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
        val upstream = if (settings.apiKey.isBlank() || settings.googleEnabled || settings.extensionsEnabled) claudeCode else anthropicApi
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
