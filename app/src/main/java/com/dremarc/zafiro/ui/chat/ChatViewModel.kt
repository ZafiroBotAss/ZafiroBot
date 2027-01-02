package com.dremarc.zafiro.ui.chat

import com.dremarc.zafiro.i18n.tr
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dremarc.zafiro.domain.imagegen.ImageGenerator
import com.dremarc.zafiro.data.welcome.WelcomeChat
import com.dremarc.zafiro.domain.welcome.AnswerAction
import com.dremarc.zafiro.domain.welcome.AnswerButton
import com.dremarc.zafiro.domain.welcome.QwenGuide
import com.dremarc.zafiro.domain.welcome.WelcomeProgress
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Conversation
import com.dremarc.zafiro.domain.model.NewMessage
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.chat.StreamActivity
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.model.WebSource
import com.dremarc.zafiro.domain.model.toInfo
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.repository.ConversationRepository
import com.dremarc.zafiro.domain.repository.MediaRepository
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.ui.common.UiEvent
import com.dremarc.zafiro.voice.ChatCommands
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import com.dremarc.zafiro.data.usage.UsageLog
import com.dremarc.zafiro.data.usage.UsageRecord
import com.dremarc.zafiro.domain.model.TokenUsage
import com.dremarc.zafiro.domain.routing.ActiveConnections
import com.dremarc.zafiro.domain.routing.ConnectionsUse
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.domain.tasks.TASK_RULE
import com.dremarc.zafiro.domain.whatsapp.WHATSAPP_RULE
import com.dremarc.zafiro.phonecontext.PhoneContextSource
import com.dremarc.zafiro.voice.CommandParser
import com.dremarc.zafiro.voice.VoiceCommand

data class ChatUiState(
    val conversations: List<Conversation> = emptyList(),
    val activeConversationId: String? = null,
    val activeTitle: String = "Zafiro",
    val messages: List<ChatMessage> = emptyList(),
    /** Partial answer of the stream belonging to the active conversation, or null. */
    val streamingText: String? = null,
    val streamingSources: List<WebSource> = emptyList(),
    val activity: StreamActivity? = null,
    val isStreaming: Boolean = false,
    val isGeneratingImage: Boolean = false,
    val draft: String = "",
    val attachments: List<Attachment> = emptyList(),
    val webSearchEnabled: Boolean = false,
    val googleEnabled: Boolean = false,
    val settings: AppSettings = AppSettings(),
    /** Consumo por id de mensaje. */
    val usage: Map<Long, UsageRecord> = emptyMap(),
    /** Botón bajo la última respuesta fija de la guía (label es clave: la UI aplica tr()). */
    val answerButton: AnswerButton? = null,
)

/** Input and transient state that is not persisted. */
private data class Transient(
    val draft: String = "",
    val attachments: List<Attachment> = emptyList(),
    val isStreaming: Boolean = false,
    val streamingConversationId: String? = null,
    val streamingText: String = "",
    val streamingSources: List<WebSource> = emptyList(),
    val activity: StreamActivity? = null,
    val isGeneratingImage: Boolean = false,
    val answerButton: AnswerButton? = null,
)

class ChatViewModel(
    private val conversations: ConversationRepository,
    private val assistant: AssistantRepository,
    private val imageGenerator: ImageGenerator,
    private val media: MediaRepository,
    private val settings: SettingsRepository,
    private val usageLog: UsageLog,
    private val chatMemory: com.dremarc.zafiro.memory.ChatMemory? = null,
    private val phoneContext: PhoneContextSource? = null,
    private val activeConnections: () -> ActiveConnections = { ActiveConnections() },
    private val welcome: WelcomeProgress? = null,
) : ViewModel() {

    /** Avisos ya dados de que las conexiones no se usan: uno por motivo, no en cada mensaje. */
    private val warnedConnections = mutableSetOf<ConnectionsUse>()

    private val activeId = MutableStateFlow<String?>(null)
    private val transient = MutableStateFlow(Transient())
    private val events = Channel<UiEvent>(Channel.BUFFERED)
    private var streamJob: Job? = null

    private val commands = Channel<String>(Channel.BUFFERED)
    val phoneCommands: Flow<String> = commands.receiveAsFlow()

    /** One-shot messages (snackbars). */
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    private val messages: Flow<List<ChatMessage>> = activeId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList<ChatMessage>()) else conversations.observeMessages(id)
    }

    val uiState: StateFlow<ChatUiState> = combine(
        conversations.observeConversations(),
        activeId,
        messages,
        transient,
        settings.settings,
    ) { list, id, msgs, t, s ->
        val streamingHere = t.isStreaming && t.streamingConversationId == id
        ChatUiState(
            conversations = list,
            activeConversationId = id,
            activeTitle = list.firstOrNull { it.id == id }?.title ?: "Zafiro",
            messages = msgs,
            streamingText = if (streamingHere) t.streamingText else null,
            streamingSources = if (streamingHere) t.streamingSources else emptyList(),
            activity = if (streamingHere) t.activity else null,
            isStreaming = t.isStreaming,
            isGeneratingImage = t.isGeneratingImage,
            answerButton = t.answerButton,
            draft = t.draft,
            attachments = t.attachments,
            webSearchEnabled = s.webSearchEnabled,
            googleEnabled = s.googleEnabled,
            settings = s,
        )
    }.combine(usageLog.data) { state, data ->
        val ids = state.messages.mapTo(HashSet()) { it.id }
        state.copy(
            usage = data.records.filter { it.messageId in ids }.associateBy { checkNotNull(it.messageId) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ChatUiState())

    fun onDraftChange(text: String) {
        transient.update { it.copy(draft = text) }
    }

    fun notify(message: String) {
        events.trySend(UiEvent.Message(message))
    }

    fun newChat() {
        activeId.value = null
        transient.update { it.copy(answerButton = null) }
    }

    /** Toggles web search for following messages and remembers the choice in settings. */
    // Web y datos de Google no van juntos: un correo malicioso podría sacar datos con una búsqueda.
    fun setWebSearch(enabled: Boolean) {
        val current = settings.settings.value
        if (enabled) com.dremarc.zafiro.domain.routing.FeatureExclusions.afterWebSearchOn(current)?.let(::notify)
        settings.save(current.copy(webSearchEnabled = enabled, googleEnabled = current.googleEnabled && !enabled))
    }

    fun setGoogle(enabled: Boolean) {
        val current = settings.settings.value
        if (enabled) com.dremarc.zafiro.domain.routing.FeatureExclusions.afterGoogleOn(current)?.let(::notify)
        settings.save(
            current.copy(
                googleEnabled = enabled,
                webSearchEnabled = current.webSearchEnabled && !enabled,
                extensionsEnabled = current.extensionsEnabled && !enabled,
            ),
        )
    }

    /** Excluye Mi Google por el mismo motivo que la web: datos privados no van a terceros. */
    fun setExtensions(enabled: Boolean) {
        val current = settings.settings.value
        if (enabled && current.googleEnabled) notify(tr("Mi Google apagado: no funciona junto a Extensiones."))
        settings.save(current.copy(extensionsEnabled = enabled, googleEnabled = current.googleEnabled && !enabled))
    }

    /** Elección del selector; [model] solo cambia al escoger un modelo de Claude. */
    fun selectEngine(engine: String, model: String?) {
        val current = settings.settings.value
        settings.save(current.copy(engine = engine, model = model ?: current.model))
    }

    fun selectConversation(id: String) {
        activeId.value = id
        transient.update { it.copy(answerButton = null) }
    }

    /** Botón bajo una respuesta fija de la guía de bienvenida. */
    fun onAnswerButton(action: AnswerAction) {
        when (action) {
            AnswerAction.SHOW_GUIDE -> {
                welcome?.restart()
                events.trySend(UiEvent.OpenHome)
            }
            AnswerAction.OPEN_RADAR -> events.trySend(UiEvent.OpenRadar)
            AnswerAction.OPEN_VOICE -> events.trySend(UiEvent.OpenVoice)
            AnswerAction.NONE -> Unit
        }
    }

    /** Respuesta fija de la guía: se guarda en el chat y no se llama a ninguna IA. */
    private fun answerLocally(text: String, answer: com.dremarc.zafiro.domain.welcome.FixedAnswer) {
        if (answer.button?.action == AnswerAction.SHOW_GUIDE) welcome?.restart()
        transient.update { it.copy(draft = "", answerButton = null) }
        viewModelScope.launch {
            val conversationId = activeId.value
                ?: conversations.createConversation(titleFor(text, emptyList())).also { activeId.value = it }
            conversations.addMessage(
                NewMessage(conversationId = conversationId, role = Role.USER, text = text, createdAt = now(), attachments = emptyList()),
            )
            conversations.addMessage(
                NewMessage(conversationId = conversationId, role = Role.ASSISTANT, text = tr(answer.text), createdAt = now()),
            )
            transient.update { it.copy(answerButton = answer.button) }
        }
    }

    fun renameConversation(id: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { conversations.renameConversation(id, clean) }
    }

    fun deleteConversation(id: String) = deleteConversations(setOf(id))

    fun deleteConversations(ids: Set<String>) {
        viewModelScope.launch {
            if (transient.value.streamingConversationId in ids) streamJob?.cancel()
            ids.forEach { conversations.deleteConversation(it) }
            if (activeId.value in ids) activeId.value = null
        }
    }

    fun addAttachment(uri: String) {
        if (transient.value.attachments.size >= MAX_ATTACHMENTS) {
            notify(tr("Máximo {0} adjuntos por mensaje", MAX_ATTACHMENTS))
            return
        }
        viewModelScope.launch {
            media.readAttachment(uri)
                .onSuccess { attachment ->
                    transient.update { current -> current.copy(attachments = current.attachments + attachment) }
                }
                .onFailure { error ->
                    notify(tr("No se pudo adjuntar el archivo: {0}", error.message ?: "error desconocido"))
                }
        }
    }

    fun removeAttachment(index: Int) {
        transient.update { current ->
            current.copy(attachments = current.attachments.filterIndexed { i, _ -> i != index })
        }
    }

    /** Sends the draft. Commands starting with /imagine go to the image generator. */
    fun send() {
        val current = transient.value
        if (current.isStreaming || current.isGeneratingImage) return
        val text = current.draft.trim()
        val attachments = current.attachments
        if (text.isEmpty() && attachments.isEmpty()) return

        if (text.startsWith(IMAGINE_COMMAND, ignoreCase = true)) {
            generateImage(text.substring(IMAGINE_COMMAND.length).trim())
            return
        }

        if (attachments.isEmpty() && ChatCommands.matches(text)) {
            commands.trySend(text)
            transient.update { it.copy(draft = "") }
            return
        }

        // Respuestas fijas de la guía: antes de elegir IA, solo la frase completa y sin adjuntos.
        WelcomeChat.fixedAnswer(text, attachments.isNotEmpty(), welcome?.state?.value)?.let {
            answerLocally(text, it)
            return
        }

        chatMemory?.captureExplicit(text, ::notify)
        // Las reglas de WhatsApp y de tareas van solo en el chat: no se guarda en las instrucciones del usuario.
        val appSettings = settings.settings.value.let {
            it.copy(systemPrompt = listOf(it.systemPrompt, WHATSAPP_RULE, TASK_RULE, welcome?.let { w -> QwenGuide.forState(w.state.value) }.orEmpty()).filter(String::isNotBlank).joinToString("\n\n"))
        }
        transient.update {
            it.copy(
                draft = "",
                attachments = emptyList(),
                isStreaming = true,
                answerButton = null,
                streamingConversationId = activeId.value,
                streamingText = "",
                streamingSources = emptyList(),
                activity = StreamActivity(),
            )
        }
        streamJob = viewModelScope.launch {
            runStream(text, attachments, appSettings)
        }
    }

    /** Image button: fills "/imagine " when the draft is empty, otherwise generates from the draft. */
    fun onImageButton() {
        val draft = transient.value.draft.trim()
        when {
            draft.isEmpty() -> onDraftChange("$IMAGINE_COMMAND ")
            draft.startsWith(IMAGINE_COMMAND, ignoreCase = true) ->
                generateImage(draft.substring(IMAGINE_COMMAND.length).trim())
            else -> generateImage(draft)
        }
    }

    fun stopGeneration() {
        streamJob?.cancel()
    }

    fun exportImage(localPath: String, destinationUri: String) {
        viewModelScope.launch {
            media.exportImage(localPath, destinationUri)
                .onSuccess { notify(tr("Imagen guardada")) }
                .onFailure { error -> notify(tr("No se pudo guardar la imagen: {0}", error.message ?: "error")) }
        }
    }

    private suspend fun runStream(
        text: String,
        attachments: List<Attachment>,
        appSettings: AppSettings,
    ) {
        val conversationId = activeId.value
            ?: conversations.createConversation(titleFor(text, attachments)).also { activeId.value = it }
        transient.update { it.copy(streamingConversationId = conversationId) }

        // History is read before the new user message is stored, so it is not duplicated.
        val history = conversations.getHistory(conversationId)
        // Si se eligió otra IA y algo obliga a Claude (Mi Google, web, Extensiones, imagen, PDF), se dice por qué.
        com.dremarc.zafiro.domain.routing.ChatRouter.forcedClaudeReason(appSettings, history, attachments)?.let(::notify)
        if (appSettings.extensionsEnabled && history.any { it.role == Role.ASSISTANT && ResponseMarks.isGoogle(it.text) }) {
            notify(tr("Extensiones apagadas en este chat porque contiene datos de Google."))
        }
        conversations.addMessage(
            NewMessage(
                conversationId = conversationId,
                role = Role.USER,
                text = text,
                createdAt = now(),
                attachments = attachments.map { it.toInfo() },
            ),
        )

        // "Qué pendientes tengo" se responde en el teléfono, sin IA.
        val local = phoneContext?.takeIf { attachments.isEmpty() && CommandParser.parse(text) == VoiceCommand.ListReminders }
        val memoryBlock = if (local == null) chatMemory?.contextBlock(text).orEmpty() else ""
        val connections = activeConnections()
        val connectionsUse = ConnectionsUse.of(appSettings, history, attachments)
        if (local == null) {
            connectionsUse.warning(connections)?.let { if (warnedConnections.add(connectionsUse)) notify(it) }
        }
        // Si otra IA falla y acaba respondiendo Claude, tampoco se usan: es lo que se avisó.
        val useConnections = connectionsUse == ConnectionsUse.API
        val withMemory = appSettings.copy(
            systemPrompt = listOf(appSettings.systemPrompt, memoryBlock).filter(String::isNotBlank).joinToString("\n\n"),
            connectionsEnabled = useConnections,
        )
        val streamSettings = if (local != null) withMemory else phoneContext?.snapshot(
            request = text,
            previous = history.lastOrNull { it.role == Role.USER }?.text.orEmpty(),
            toolsActive = appSettings.webSearchEnabled || appSettings.extensionsEnabled ||
                (useConnections && connections.servers),
        )?.attach(withMemory) ?: withMemory
        val answer = StringBuilder()
        var sources: List<WebSource> = emptyList()
        var pendingText: Job? = null
        // Puede haber más de uno: una IA externa que responde vacío y luego Claude.
        val consumed = mutableListOf<TokenUsage>()
        try {
            val replies = if (local != null) flowOf<StreamEvent>(StreamEvent.TextDelta(local.pendingAnswer()))
            else assistant.streamReply(streamSettings, history, text, attachments)
            replies.collect { event ->
                transient.value.activity?.onEvent(event)
                when (event) {
                    is StreamEvent.Engine, is StreamEvent.Activity -> Unit
                    is StreamEvent.TextDelta -> {
                        answer.append(event.text)
                        if (pendingText?.isActive != true) {
                            pendingText = viewModelScope.launch {
                                delay(STREAM_PUBLISH_MS)
                                transient.update { it.copy(streamingText = answer.toString()) }
                            }
                        }
                    }
                    is StreamEvent.Usage -> consumed += event.usage
                    is StreamEvent.Limits -> usageLog.updateLimits(event.limits)
                    is StreamEvent.Sources -> {
                        sources = event.sources
                        transient.update { it.copy(streamingSources = event.sources) }
                    }
                }
            }
        } catch (e: ChatException) {
            notify(e.error.userMessage)
        } catch (e: IOException) {
            notify(AppError.Network.userMessage)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            notify(AppError.Unknown(e.message ?: "desconocido").userMessage)
        } finally {
            // Runs even when the user pressed Stop: keep the partial answer.
            pendingText?.cancel()
            withContext(NonCancellable) {
                var messageId: Long? = null
                if (answer.isNotEmpty()) {
                    messageId = runCatching {
                        conversations.addMessage(
                            NewMessage(
                                conversationId = conversationId,
                                role = Role.ASSISTANT,
                                text = answer.toString(),
                                createdAt = now(),
                                sources = sources,
                            ),
                        )
                    }.getOrNull()
                }
                consumed.forEach { usageLog.record(it, messageId) }
                if (messageId != null) chatMemory?.turnFinished(conversationId)
                transient.update {
                    it.copy(
                        isStreaming = false,
                        streamingConversationId = null,
                        streamingText = "",
                        streamingSources = emptyList(),
                        activity = null,
                    )
                }
            }
        }
    }

    private fun generateImage(prompt: String) {
        if (prompt.isBlank()) {
            notify(tr("Uso: /imagine <descripción de la imagen>"))
            return
        }
        if (transient.value.isGeneratingImage) return
        transient.update { it.copy(draft = "", isGeneratingImage = true) }

        viewModelScope.launch {
            try {
                val conversationId = activeId.value
                    ?: conversations.createConversation(titleFor(tr("Imagen: {0}", prompt), emptyList()))
                        .also { activeId.value = it }
                conversations.addMessage(
                    NewMessage(conversationId, Role.USER, "$IMAGINE_COMMAND $prompt", now()),
                )
                imageGenerator.generate(prompt)
                    .onSuccess { image ->
                        val path = media.saveImage(image.bytes, image.mimeType)
                        conversations.addMessage(
                            NewMessage(
                                conversationId = conversationId,
                                role = Role.ASSISTANT,
                                text = tr("Imagen generada para: {0}", prompt),
                                createdAt = now(),
                                imagePath = path,
                            ),
                        )
                    }
                    .onFailure { error ->
                        notify(tr("No se pudo generar la imagen: {0}", error.message ?: "error desconocido"))
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sin esto, un fallo al guardar (disco lleno) cierra la app.
                notify(tr("No se pudo generar la imagen: {0}", e.message ?: "error desconocido"))
            } finally {
                transient.update { it.copy(isGeneratingImage = false) }
            }
        }
    }

    private fun titleFor(text: String, attachments: List<Attachment>): String {
        val base = text.ifBlank { attachments.firstOrNull()?.name.orEmpty() }
            .replace('\n', ' ')
            .trim()
        return when {
            base.isEmpty() -> tr("Nueva conversación")
            base.length > TITLE_MAX_LENGTH -> base.take(TITLE_MAX_LENGTH) + "…"
            else -> base
        }
    }

    private fun now(): Long = System.currentTimeMillis()

    private companion object {
        const val MAX_ATTACHMENTS = 5
        const val TITLE_MAX_LENGTH = 40
        const val IMAGINE_COMMAND = "/imagine"
        const val STOP_TIMEOUT_MS = 5_000L
        const val STREAM_PUBLISH_MS = 100L
    }
}
