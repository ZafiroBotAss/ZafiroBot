package com.dremarc.zafiro.ui.chat

import com.dremarc.zafiro.ui.common.ZIcons
import androidx.compose.material.icons.filled.Link
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.R
import com.dremarc.zafiro.ui.chat.components.WhatsAppActions
import androidx.compose.foundation.layout.statusBarsPadding
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.dremarc.zafiro.ui.anim.PiscesLoader
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.voice.MicPermission
import com.dremarc.zafiro.data.voice.SpeechInput
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.data.voice.TtsController
import com.dremarc.zafiro.domain.model.Conversation
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.ui.chat.components.AssistantMessage
import com.dremarc.zafiro.ui.chat.components.Composer
import com.dremarc.zafiro.ui.chat.components.DeleteDialog
import com.dremarc.zafiro.ui.chat.components.RenameDialog
import com.dremarc.zafiro.ui.chat.components.UserMessage
import com.dremarc.zafiro.ui.common.UiEvent
import com.dremarc.zafiro.ui.welcome.FixedAnswerButton
import java.io.File
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.chat.components.ArenaModelSheet
import com.dremarc.zafiro.ui.chat.components.ModelChoiceChip
import com.dremarc.zafiro.ui.chat.components.engineLabel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.saveable.rememberSaveable

object ArenaChrome {
    val tabBarHeight = 88.dp
}

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenConversations: () -> Unit,
    onOpenConnections: (() -> Unit)? = null,
    onOpenVoice: (() -> Unit)? = null,
    /** Botón «Hablar con Zafiro» de una respuesta fija de la guía (abre la voz con la pista del siguiente paso). */
    onGuideOpenVoice: () -> Unit = { onOpenVoice?.invoke() },
    onOpenHome: () -> Unit = {},
    onOpenRadar: () -> Unit = {},
    hasExtensions: Boolean = false,
    isOpenCodeInstalled: () -> Boolean = { false },
    whatsApp: WhatsAppActions = WhatsAppActions(),
    tasks: com.dremarc.zafiro.ui.chat.components.TaskActions = com.dremarc.zafiro.ui.chat.components.TaskActions(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val speech = remember { SpeechInput(context.applicationContext) }
    val tts = remember {
        TtsController(context.applicationContext, (context.applicationContext as ZafiroApplication).container::voiceSpeaker)
    }
    val speakingId by tts.speakingId.collectAsStateWithLifecycle()

    var listening by remember { mutableStateOf(false) }
    var draftBeforeSpeech by remember { mutableStateOf("") }
    var dictated by remember { mutableStateOf<String?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSavePath by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }
    var deleteTarget by remember { mutableStateOf<Conversation?>(null) }
    var choosingModel by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasExtensions, state.settings.extensionsEnabled) {
        if (!hasExtensions && state.settings.extensionsEnabled) viewModel.setExtensions(false)
    }

    DisposableEffect(Unit) {
        onDispose {
            speech.release()
            tts.shutdown()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                UiEvent.OpenHome -> onOpenHome()
                UiEvent.OpenRadar -> onOpenRadar()
                UiEvent.OpenVoice -> onGuideOpenVoice()
            }
        }
    }

    // Keep the newest content visible while streaming unless the user scrolled far up.
    LaunchedEffect(state.messages.size, state.streamingText?.length, state.isGeneratingImage) {
        if (listState.firstVisibleItemIndex < 3) listState.animateScrollToItem(0)
    }

    // Speech-to-text: the recognised text is appended to whatever was typed before.
    fun startListening() {
        val base = state.draft
        draftBeforeSpeech = if (base.isBlank()) "" else base.trimEnd() + " "
        listening = true
        speech.start(
            onPartialText = { viewModel.onDraftChange(draftBeforeSpeech + it) },
            onFinalText = {
                dictated = draftBeforeSpeech + it
                viewModel.onDraftChange(draftBeforeSpeech + it)
            },
            onFailure = { message ->
                listening = false
                viewModel.notify(message)
            },
            onFinished = { listening = false },
        )
    }

    val requestMicPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startListening() else {
            viewModel.notify(tr("Permiso de micrófono denegado"))
            MicPermission.onDenied(context)
        }
    }

    fun onMicClick() {
        if (listening) {
            speech.stop()
            listening = false
            return
        }
        if (!speech.isAvailable()) {
            viewModel.notify(tr("Reconocimiento de voz no disponible en este dispositivo"))
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.addAttachment(uri.toString())
    }
    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addAttachment(uri.toString())
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        if (saved && uri != null) viewModel.addAttachment(uri.toString())
    }
    val saveImage = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg"),
    ) { uri ->
        val path = pendingSavePath
        if (uri != null && path != null) viewModel.exportImage(path, uri.toString())
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "photo-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraUri = uri
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            viewModel.notify(tr("No hay ninguna aplicación de cámara disponible"))
        }
    }

    Scaffold(
        containerColor = Arena.background,
        contentColor = Arena.textPrimary,
        topBar = {
            ChatTopBar(
                conversation = state.conversations.firstOrNull { it.id == state.activeConversationId },
                onConversations = onOpenConversations,
                onConnections = onOpenConnections,
                onNewChat = { viewModel.newChat() },
                // En un chat nuevo y vacío el botón «Nuevo chat» no haría nada: se oculta.
                canStartNew = state.messages.isNotEmpty() || state.streamingText != null,
                onRename = { renameTarget = it },
                onDelete = { deleteTarget = it },
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = ArenaChrome.tabBarHeight))
        },
        bottomBar = {
            Composer(
                draft = state.draft,
                onDraftChange = viewModel::onDraftChange,
                attachments = state.attachments,
                onRemoveAttachment = viewModel::removeAttachment,
                webSearchEnabled = state.webSearchEnabled,
                onToggleWebSearch = viewModel::setWebSearch,
                googleEnabled = state.googleEnabled,
                onToggleGoogle = viewModel::setGoogle,
                isStreaming = state.isStreaming,
                isGeneratingImage = state.isGeneratingImage,
                isListening = listening,
                onAttachGallery = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onAttachCamera = { launchCamera() },
                onAttachDocument = {
                    pickDocument.launch(arrayOf("application/pdf", "text/*", "application/json"))
                },
                onMicClick = { onMicClick() },
                onOpenVoice = onOpenVoice,
                onImageClick = { viewModel.onImageButton() },
                onSend = {
                    // Si corregiste lo dictado antes de enviar, Zafiro aprende el cambio (solo en el teléfono).
                    dictated?.let { heard ->
                        if (heard != state.draft) (context.applicationContext as ZafiroApplication).container.learnTranscript(heard, state.draft)
                    }
                    dictated = null
                    viewModel.send()
                },
                onStop = { viewModel.stopGeneration() },
                extensionsEnabled = state.settings.extensionsEnabled,
                onToggleExtensions = { enable ->
                    if (enable && !hasExtensions) viewModel.notify(tr("Añade una extensión en Ajustes primero")) else viewModel.setExtensions(enable)
                },
                modelSelector = {
                    ModelChoiceChip(
                        label = engineLabel(state.settings, tr("Auto"), state.messages, state.attachments),
                        onClick = { choosingModel = true },
                    )
                },
            )
        },
    ) { padding ->
        val streamingText = state.streamingText
        Box(Modifier.fillMaxSize()) {
            if (state.messages.isEmpty() && streamingText == null && !state.isGeneratingImage) {
                EmptyChat(
                    modifier = Modifier.padding(padding),
                    onSuggestion = { text ->
                        when {
                            state.isStreaming || state.isGeneratingImage ->
                                viewModel.notify(tr("Espera a que termine la respuesta."))
                            state.draft.isNotBlank() || state.attachments.isNotEmpty() ->
                                viewModel.notify(tr("Envía o borra lo que ya escribiste antes de usar una sugerencia."))
                            else -> {
                                dictated = null
                                viewModel.onDraftChange(text)
                                viewModel.send()
                            }
                        }
                    },
                )
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.screenMargin,
                        end = Spacing.screenMargin,
                        top = padding.calculateTopPadding() + Spacing.md,
                        bottom = padding.calculateBottomPadding() + Spacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                ) {
                    if (state.isGeneratingImage) {
                        item(key = "generating-image") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                PiscesLoader(size = 18.dp)
                                Text(tr("Generando imagen…"), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (streamingText != null) {
                        item(key = "streaming") {
                            AssistantMessage(
                                modifier = Modifier.animateItem(),
                                text = streamingText,
                                sources = state.streamingSources,
                                imagePath = null,
                                isStreaming = true,
                                activity = state.activity,
                                isSpeaking = false,
                                onSpeak = {},
                                onStopSpeaking = {},
                                onSaveImage = {},
                            )
                        }
                    }
                    // Respuesta fija con botón: va justo debajo de la última respuesta (en esta lista, antes de los mensajes).
                    val answerButton = state.answerButton
                    if (answerButton != null && streamingText == null && state.messages.lastOrNull()?.role == Role.ASSISTANT) {
                        item(key = "answer-button") {
                            FixedAnswerButton(answerButton, onClick = { viewModel.onAnswerButton(answerButton.action) }, modifier = Modifier.animateItem())
                        }
                    }
                    items(state.messages.asReversed(), key = { it.id }) { message ->
                        if (message.role == Role.USER) {
                            UserMessage(text = message.text, attachments = message.attachments, modifier = Modifier.animateItem())
                        } else {
                            AssistantMessage(
                                modifier = Modifier.animateItem(),
                                usage = state.usage[message.id],
                                whatsApp = whatsApp,
                                tasks = tasks,
                                messageId = message.id,
                                text = message.text,
                                sources = message.sources,
                                imagePath = message.imagePath,
                                isStreaming = false,
                                isSpeaking = speakingId == message.id.toString(),
                                onSpeak = { tts.speak(message.id, message.text) },
                                onStopSpeaking = { tts.stop() },
                                onSaveImage = { path ->
                                    pendingSavePath = path
                                    saveImage.launch("zafiro-${message.id}.jpg")
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (choosingModel) {
        ArenaModelSheet(
            settings = state.settings,
            onSelect = { engine, model -> viewModel.selectEngine(engine, model) },
            onDismiss = { choosingModel = false },
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            initialTitle = target.title,
            onConfirm = { newTitle ->
                viewModel.renameConversation(target.id, newTitle)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { target ->
        DeleteDialog(
            title = target.title,
            onConfirm = {
                viewModel.deleteConversation(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun ChatTopBar(
    conversation: Conversation?,
    onConversations: () -> Unit,
    onConnections: (() -> Unit)?,
    onNewChat: () -> Unit,
    canStartNew: Boolean,
    onRename: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Arena.background)
            .statusBarsPadding()
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onConversations) {
            Icon(ZIcons.Menu, contentDescription = tr("Abrir conversaciones"), tint = Arena.textPrimary)
        }
        Text(
            text = conversation?.title?.takeIf { it.isNotBlank() } ?: tr("Nuevo chat"),
            style = MaterialTheme.typography.titleLarge,
            color = Arena.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.xs),
        )
        if (onConnections != null) {
            // Con etiqueta: el icono de enlace solo no decía a dónde lleva.
            TextButton(onClick = onConnections, contentPadding = PaddingValues(horizontal = Spacing.md)) {
                Icon(Icons.Filled.Hub, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(18.dp))
                Text(
                    tr("Conexiones"),
                    style = MaterialTheme.typography.labelLarge,
                    color = Arena.accentText,
                    modifier = Modifier.padding(start = Spacing.xs),
                )
            }
        }
        if (canStartNew) {
            IconButton(onClick = onNewChat) {
                Icon(ZIcons.NewChat, contentDescription = tr("Nuevo chat"), tint = Arena.textPrimary)
            }
        }
        if (conversation != null) {
            var open by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { open = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = tr("Más opciones"), tint = Arena.textPrimary)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Renombrar")) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { open = false; onRename(conversation) },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Eliminar")) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = { open = false; onDelete(conversation) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyChat(modifier: Modifier = Modifier, onSuggestion: (String) -> Unit) {
    val suggestions = remember { com.dremarc.zafiro.ui.home.homeSuggestions().take(3) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screenMargin, vertical = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        PiscesLoader(size = 64.dp, animating = false)
        Text(
            tr("Empieza una conversación"),
            style = MaterialTheme.typography.headlineSmall,
            color = Arena.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.lg),
        )
        Text(
            tr("Escribe o dicta tu pregunta, o prueba una de estas:"),
            style = MaterialTheme.typography.bodyMedium,
            color = Arena.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.lg),
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            suggestions.forEach { text ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(Arena.card)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { onSuggestion(text) }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(18.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = Arena.textPrimary, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
