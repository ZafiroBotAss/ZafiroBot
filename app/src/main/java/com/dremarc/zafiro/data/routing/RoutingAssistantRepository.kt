package com.dremarc.zafiro.data.routing

import com.dremarc.zafiro.data.freeai.FreeProviderStream
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.NativeLocal
import com.dremarc.zafiro.domain.model.freeSettingsFor
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.routing.ChatRoute
import com.dremarc.zafiro.domain.routing.ChatRouter
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.domain.welcome.QwenGuide
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.voice.offline.OfflinePolicy
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.data.localai.WebEscalation

/**
 * Reemplaza al antiguo SwitchingAssistantRepository. Elige la IA con [ChatRouter]:
 * los proveedores gratis pasan al siguiente solo si fallan antes del primer texto;
 * al final responde Claude, como siempre. Los que acaban de fallar descansan un rato.
 */
class RoutingAssistantRepository(
    private val anthropicApi: AssistantRepository,
    private val claudeCode: AssistantRepository,
    private val free: FreeProviderStream,
    /** OpenCode de la Terminal; null si no está disponible: se avisa, no se pasa a Claude. */
    private val openCode: AssistantRepository? = null,
    /** En automático, plazo para el primer texto de cada proveedor gratis. */
    private val firstTextTimeoutMs: Long = FIRST_TEXT_TIMEOUT_MS,
    /** Reloj monótono en milisegundos. */
    clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val web: WebEscalation? = null,
    /** Sin internet no se prueba ninguna IA en la nube: responde la del teléfono o se dice al instante lo que sí se puede. */
    private val online: () -> Boolean = { true },
) : AssistantRepository {
    private val cooldown = ProviderCooldown(clock)

    override fun streamReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> = flow {
        if (!online()) {
            offlineReply(settings, history, userText, attachments)
            return@flow
        }
        val route = ChatRouter.route(settings, history, attachments)
        if (route is ChatRoute.Unavailable) throw ChatException(AppError.Unavailable(route.message))
        if (route is ChatRoute.OpenCode) {
            val upstream = openCode
                ?: throw ChatException(AppError.Unavailable(tr("OpenCode no está disponible.")))
            var emittedText = false
            emit(StreamEvent.Engine("OpenCode"))
            upstream.streamReply(hideQwenGuide(settings), ResponseMarks.withoutNotes(history), userText, attachments).collect {
                if (it is StreamEvent.TextDelta) emittedText = true
                emit(it)
            }
            if (!emittedText) throw ChatException(AppError.Server(tr("respuesta vacía")))
            emit(StreamEvent.TextDelta(ResponseMarks.via("OpenCode")))
            return@flow
        }
        var freeError: ChatException? = null
        val outward = ResponseMarks.withoutNotes(history)
        val resting = mutableListOf<ChatProvider>()
        if (route is ChatRoute.Free && route.providers == listOf<ChatProvider>(FreeProvider.LOCAL) &&
            attachments.isEmpty() && web?.wanted(userText) == true
        ) {
            if (!web.online()) {
                emit(StreamEvent.Engine(FreeProvider.LOCAL.label))
                emit(StreamEvent.TextDelta(tr("Para responder esto, conéctate a una red.")))
                return@flow
            }
            if (settings.freeSettingsFor(FreeProvider.GROQ).activeKeys.isNotEmpty()) {
                val asked = settings.copy(
                    systemPrompt = settings.systemPrompt.replace(privateBlocks, "").trim() + "\n\n" + WEB_RULE,
                    providerWebSearch = true,
                )
                if (tryFree(FreeProvider.GROQ, false, asked, emptyList(), userText, emptyList(), Failure())) return@flow
            }
        }
        if (route is ChatRoute.Free) {
            for (provider in route.providers) {
                // El elegido a propósito se prueba siempre.
                if (!route.strict && cooldown.isCooling(provider, settings.freeSettingsFor(provider))) {
                    resting += provider
                    continue
                }
                val failure = Failure()
                if (tryFree(provider, route.strict, settings, history, userText, attachments, failure)) return@flow
                failure.error?.let { freeError = it }
            }
        }
        var claudeText = false
        try {
            emitClaude(hideQwenGuide(settings), outward, userText, attachments) { claudeText = true }
        } catch (e: ChatException) {
            // Sin respaldo, mejor probar los que descansaban que dejar al usuario sin respuesta.
            if (!claudeText) {
                for (provider in resting) {
                    val failure = Failure()
                    if (tryFree(provider, false, settings, history, userText, attachments, failure)) return@flow
                    failure.error?.let { freeError = it }
                }
            }
            // Sin Claude configurado, el fallo útil es el del proveedor externo, no "falta la API key".
            val unusable = e.error === AppError.MissingApiKey || e.error === AppError.LinuxMissing
            throw if (unusable) freeError ?: e else e
        }
    }

    private class Failure(var error: ChatException? = null)

    /** Corta un proveedor colgado: sin texto a tiempo, falla y se prueba el siguiente. */
    private fun Flow<StreamEvent>.requireTextWithin(timeoutMs: Long): Flow<StreamEvent> = channelFlow {
        var watchdog: Job? = null
        val reader = launch(start = CoroutineStart.LAZY) {
            try {
                collect {
                    if (it is StreamEvent.TextDelta) watchdog?.cancel()
                    send(it)
                }
            } catch (e: ChatException) {
                // Cerrar el canal entrega antes lo ya enviado; fallar el scope podría perderlo.
                close(e)
            }
        }
        watchdog = launch {
            delay(timeoutMs)
            close(ChatException(AppError.Server(tr("el proveedor no respondió a tiempo")), httpStatus = 408))
            reader.cancel()
        }
        reader.invokeOnCompletion { watchdog?.cancel() }
        reader.start()
    }.buffer(Channel.RENDEZVOUS)

    private companion object {
        val privateBlocks = Regex("(?s)<(datos_telefono|memoria_usuario|datos_whatsapp)\\b.*?</\\1>")
        const val WEB_RULE = "Busca en internet y responde corto y directo, sin marcas de cita."
        const val FIRST_TEXT_TIMEOUT_MS = 10_000L
        const val LOCAL_TIMEOUT_FACTOR = 4
        /** 90 s: el mismo tope que el arranque del motor y que el plazo de la voz. */
        const val NATIVE_TIMEOUT_FACTOR = 9
    }

    /**
     * Sin internet: nada sale a la nube. Si la IA del teléfono (Qwen) está instalada y activa, responde ella, con su
     * plazo de 90 s; si falla o no está, se dice al instante lo que sí funciona. Nunca cae a otra IA con este texto.
     */
    private suspend fun FlowCollector<StreamEvent>.offlineReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ) {
        if (NativeLocal.engine != null && attachments.isEmpty()) {
            try {
                if (tryFree(FreeProvider.LOCAL, true, settings, history, userText, attachments, Failure())) return
            } catch (e: ChatException) {
                emit(StreamEvent.TextDelta(e.error.userMessage + " " + OfflinePolicy.whatStillWorks()))
                return
            }
        }
        emit(StreamEvent.Engine(tr("Sin internet")))
        emit(StreamEvent.TextDelta(OfflinePolicy.noAiMessage()))
    }

    /** True si el proveedor respondió con texto. Un error tras emitir texto se propaga. */
    private suspend fun FlowCollector<StreamEvent>.tryFree(
        provider: ChatProvider,
        strict: Boolean,
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
        failure: Failure,
    ): Boolean {
        var emittedText = false
        var failed = false
        emit(StreamEvent.Engine(provider.label))
        val visible = if (provider == FreeProvider.LOCAL) history else ResponseMarks.withoutNotes(history)
        // El bloque de la guía es solo para Qwen local: ninguna otra IA lo recibe.
        val sent = if (provider == FreeProvider.LOCAL) settings else hideQwenGuide(settings)
        val replies = free.stream(provider, sent, visible, userText, attachments)
        (if (strict) replies else replies.requireTextWithin(
            // Un modelo en el teléfono tarda más en arrancar.
            when {
                settings.providerWebSearch -> firstTextTimeoutMs * LOCAL_TIMEOUT_FACTOR
                provider == FreeProvider.LOCAL && NativeLocal.engine != null -> firstTextTimeoutMs * NATIVE_TIMEOUT_FACTOR
                provider == FreeProvider.LOCAL || (provider is CustomProvider && provider.url.startsWith("http://")) -> firstTextTimeoutMs * LOCAL_TIMEOUT_FACTOR
                else -> firstTextTimeoutMs
            },
        ))
            .onEach { if (it is StreamEvent.TextDelta) emittedText = true }
            .catch { e ->
                if (e !is ChatException || emittedText) throw e
                cooldown.failed(provider, settings.freeSettingsFor(provider), e)
                if (strict) throw e
                failed = true
                failure.error = e
            }
            .collect { emit(it) }
        if (strict && !emittedText) throw ChatException(AppError.Server("respuesta vacía"))
        if (failed || !emittedText) return false
        cooldown.succeeded(provider)
        emit(StreamEvent.TextDelta(ResponseMarks.via(provider.label)))
        return true
    }

    private suspend fun FlowCollector<StreamEvent>.emitClaude(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
        onText: () -> Unit,
    ) {
        // Como antes: con API key va a la API; sin ella, o con Google, Claude Code.
        val upstream = if (settings.apiKey.isBlank() || settings.googleEnabled || settings.extensionsEnabled) claudeCode else anthropicApi
        var marked = false
        emit(StreamEvent.Engine("Claude"))
        upstream.streamReply(settings, history, userText, attachments).collect { event ->
            if (event is StreamEvent.TextDelta) onText()
            if (settings.googleEnabled && !marked && event is StreamEvent.TextDelta) {
                marked = true
                emit(StreamEvent.TextDelta(ResponseMarks.GOOGLE_HEADER))
            }
            emit(event)
        }
    }
}

/** Quita el bloque de la guía de bienvenida del prompt (para todo lo que no sea Qwen local). */
internal fun hideQwenGuide(settings: AppSettings): AppSettings {
    val clean = QwenGuide.stripFrom(settings.systemPrompt)
    return if (clean == settings.systemPrompt) settings else settings.copy(systemPrompt = clean)
}
