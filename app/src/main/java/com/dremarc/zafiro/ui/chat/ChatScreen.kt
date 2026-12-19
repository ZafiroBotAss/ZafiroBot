package com.dremarc.zafiro.ui.chat

import com.dremarc.zafiro.ui.common.ZIcons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.R
import com.dremarc.zafiro.ui.chat.components.WhatsAppActions
import com.dremarc.zafiro.ui.common.AcrylicBox
import androidx.compose.foundation.layout.statusBarsPadding
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.voice.SpeechInput
import com.dremarc.zafiro.data.voice.TtsController
import com.dremarc.zafiro.domain.model.Conversation
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.ui.chat.components.AssistantMessage
import com.dremarc.zafiro.ui.chat.components.Composer
import com.dremarc.zafiro.ui.chat.components.ConversationDrawer
import com.dremarc.zafiro.ui.chat.components.DeleteDialog
import com.dremarc.zafiro.ui.chat.components.RenameDialog
import com.dremarc.zafiro.ui.chat.components.UserMessage
import com.dremarc.zafiro.ui.common.UiEvent
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import com.dremarc.zafiro.ui.theme.Spacing
import androidx.compose.runtime.saveable.rememberSaveable
import com.dremarc.zafiro.ui.chat.components.ModelSheet
import com.dremarc.zafiro.ui.chat.components.ModelChip

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenSettings: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenExtensions: () -> Unit = {},
    onOpenVoice: (() -> Unit)? = null,
    hasExtensions: Boolean = false,
    isOpenCodeInstalled: () -> Boolean = { false },
    whatsApp: WhatsAppActions = WhatsAppActions(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val haze = remember { HazeState() }

    val speech = remember { SpeechInput(context.applicationContext) }
    val tts = remember { TtsController(context.applicationContext) }
    val speakingId by tts.speakingId.collectAsStateWithLifecycle()

    var listening by remember { mutableStateOf(false) }
    var draftBeforeSpeech by remember { mutableStateOf("") }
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
            if (event is UiEvent.Message) snackbarHostState.showSnackbar(event.text)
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
            onFinalText = { viewModel.onDraftChange(draftBeforeSpeech + it) },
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
        if (granted) startListening() else viewModel.notify(tr("Permiso de micrófono denegado"))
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

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ConversationDrawer(
                conversations = state.conversations,
                activeId = state.activeConversationId,
                onNewChat = {
                    viewModel.newChat()
                    scope.launch { drawerState.close() }
                },
                onSelect = { id ->
                    viewModel.selectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onRename = { renameTarget = it },
                onDelete = { deleteTarget = it },
                onDeleteMany = viewModel::deleteConversations,
                isOpen = drawerState.isOpen,
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                },
                onOpenTerminal = {
                    scope.launch { drawerState.close() }
                    onOpenTerminal()
                },
                onOpenRadar = {
                    scope.launch { drawerState.close() }
                    onOpenRadar()
                },
                onOpenWhatsApp = {
                    scope.launch { drawerState.close() }
                    onOpenWhatsApp()
                },
                onOpenUsage = {
                    scope.launch { drawerState.close() }
                    onOpenUsage()
                },
                onOpenExtensions = {
                    scope.launch { drawerState.close() }
                    onOpenExtensions()
                },
            )
        },
    ) {
        // El contenido ocupa toda la pantalla y pasa por detrás de las barras: es lo que desenfoca el acrílico.
        Scaffold(
            topBar = {
                ChatTopBar(
                    haze = haze,
                    conversation = state.conversations.firstOrNull { it.id == state.activeConversationId },
                    onMenu = { scope.launch { drawerState.open() } },
                    onNewChat = { viewModel.newChat() },
                    onRename = { renameTarget = it },
                    onDelete = { deleteTarget = it },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Composer(
                    haze = haze,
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
                    onSend = { viewModel.send() },
                    onStop = { viewModel.stopGeneration() },
                    extensionsEnabled = state.settings.extensionsEnabled,
                    onToggleExtensions = { enable ->
                        // Sin nada configurado se abre la pantalla para añadirlo.
                        if (enable && !hasExtensions) onOpenExtensions() else viewModel.setExtensions(enable)
                    },
                    modelSelector = {
                        ModelChip(state.settings, state.messages, state.attachments) { choosingModel = true }
                    },
                )
            },
        ) { padding ->
            val streamingText = state.streamingText
            Box(Modifier.fillMaxSize().haze(haze)) {
                if (state.messages.isEmpty() && streamingText == null && !state.isGeneratingImage) {
                    HomeContent(
                        cards = listOf(
                            HomeCard(tr("Radar"), tr("Tu día de un vistazo"), R.drawable.photo_radar, onOpenRadar),
                            HomeCard("WhatsApp", tr("Resume y responde"), R.drawable.photo_chat, onOpenWhatsApp),
                            HomeCard(tr("Uso"), tr("Tokens y límites"), R.drawable.photo_usage, onOpenUsage),
                            HomeCard(tr("Terminal"), tr("Linux y herramientas"), R.drawable.photo_terminal, onOpenTerminal),
                        ) + listOfNotNull(
                            onOpenVoice?.let { HomeCard(tr("Voz"), tr("Habla con Zafiro"), R.drawable.photo_voice, it, hueShift = false) },
                        ),
                        onSuggestion = viewModel::onDraftChange,
                        insets = padding,
                    )
                } else {
                    // reverseLayout keeps the newest item anchored at the bottom.
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = padding.calculateTopPadding() + 12.dp,
                            bottom = padding.calculateBottomPadding() + 12.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                    if (state.isGeneratingImage) {
                        item(key = "generating-image") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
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
                    items(state.messages.asReversed(), key = { it.id }) { message ->
                        if (message.role == Role.USER) {
                            UserMessage(text = message.text, attachments = message.attachments, modifier = Modifier.animateItem())
                        } else {
                            AssistantMessage(
                                modifier = Modifier.animateItem(),
                                usage = state.usage[message.id],
                                whatsApp = whatsApp,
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
    }

    if (choosingModel) {
        ModelSheet(
            settings = state.settings,
            onSelect = { engine, model ->
                viewModel.selectEngine(engine, model)
                choosingModel = false
            },
            onOpenUsage = {
                choosingModel = false
                onOpenUsage()
            },
            onDismiss = { choosingModel = false },
            isOpenCodeInstalled = isOpenCodeInstalled,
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

/**
 * Barra flotante de acrílico: menú a la izquierda y, a la derecha, chat nuevo con las opciones
 * del chat abierto. El centro queda libre para leer.
 */
@Composable
private fun ChatTopBar(
    haze: HazeState,
    conversation: Conversation?,
    onMenu: () -> Unit,
    onNewChat: () -> Unit,
    onRename: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        AcrylicBox(haze, CircleShape) {
            IconButton(onClick = onMenu) {
                Icon(ZIcons.Menu, contentDescription = tr("Abrir conversaciones"))
            }
        }
        AcrylicBox(haze, CircleShape) {
            Row {
                IconButton(onClick = onNewChat) {
                    Icon(ZIcons.NewChat, contentDescription = tr("Nuevo chat"))
                }
                if (conversation != null) {
                    var open by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { open = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = tr("Más opciones"))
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
    }
}
