package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.common.AcrylicTopBar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.compose.foundation.layout.fillMaxSize
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.domain.routing.FeatureExclusions
import androidx.activity.compose.BackHandler
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.FilterChip
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.dremarc.zafiro.ui.common.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.dremarc.zafiro.ui.common.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.UiEvent
import com.dremarc.zafiro.domain.model.ClaudeModel
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.ui.theme.Spacing

private val MODEL_SUGGESTIONS = ClaudeModel.values().map { it.id }

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    updateSection: @Composable () -> Unit = {},
    backupSection: @Composable () -> Unit = {},
    languageSection: @Composable () -> Unit = {},
    aiContextSection: @Composable () -> Unit = {},
    onOpenMods: () -> Unit = {},
    onOpenExtensions: () -> Unit = {},
    onOpenConnections: () -> Unit = {},
    onOpenMessages: () -> Unit = {},
    onOpenPending: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
    /** «Guía de inicio»: vuelve a mostrar los primeros pasos y lleva a Inicio. */
    onOpenGuide: () -> Unit = {},
    /** Avisa si hay una subpantalla abierta (con su botón de volver) para ocultar la barra inferior. */
    onSubpageChange: (Boolean) -> Unit = {},
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showKey by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showDisclosure by remember { mutableStateOf(false) }
    BackHandler(enabled = page != null || category != null) { if (page != null) page = null else category = null }
    LaunchedEffect(page, category) { onSubpageChange(page != null || category != null) }
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val setup = rememberSetupList(tick)
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun openCategory(target: SettingsCategory, showAdvanced: Boolean) {
        category = target
        expanded = showAdvanced
        page = null
    }

    fun openItem(item: SettingsItem) {
        when (item) {
            SettingsItem.MODS -> onOpenMods()
            SettingsItem.EXTENSIONS -> onOpenExtensions()
            SettingsItem.CONNECTIONS -> onOpenConnections()
            SettingsItem.PENDING -> onOpenPending()
            SettingsItem.MEMORY -> onOpenMemory()
            SettingsItem.CLOUD_PRIVACY -> openCategory(placeOf(SettingsItem.VOICE_OUTPUT).category, placeOf(SettingsItem.VOICE_OUTPUT).advanced)
            else -> {
                val target = pageOf(item)
                if (target != null) page = target else placeOf(item).let { openCategory(it.category, it.advanced) }
            }
        }
    }

    fun onSetupAction(step: SetupStep) {
        when (step) {
            SetupStep.MICROPHONE -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            SetupStep.ASSISTANT -> openAssistantSettings(context)
            SetupStep.OVERLAY -> openOverlaySettings(context)
            SetupStep.OFFLINE_VOICE -> placeOf(SettingsItem.SPEECH_ENGINE).let { openCategory(it.category, it.advanced) }
            SetupStep.ACCESSIBILITY -> showDisclosure = true
        }
    }

    if (showDisclosure) AccessibilityDisclosureDialog(onDismiss = { showDisclosure = false })

    @Composable
    fun itemRow(item: SettingsItem, inSearch: Boolean) {
        val summary = if (inSearch) tr(placeOf(item).category.title) + " · " + tr(item.summary) else tr(item.summary)
        when (item) {
            SettingsItem.DARK_THEME -> ThemeRow(darkTheme = draft.darkTheme, onChange = { value ->
                viewModel.edit { it.copy(darkTheme = value) }
                viewModel.save()
            })
            else -> MenuRow(
                icon = item.icon(),
                title = tr(item.title),
                summary = summary,
                onClick = { openItem(item) },
                value = when (item) {
                    SettingsItem.MODEL -> tr("Ahora: {0}", draft.model.ifBlank { AppSettings.DEFAULT_MODEL })
                    SettingsItem.APPEARANCE -> if (draft.webSearchEnabled) tr("Búsqueda web: activada") else tr("Búsqueda web: apagada")
                    else -> null
                },
            )
        }
    }

    @Composable
    fun itemCard(item: SettingsItem) {
        when (item) {
            SettingsItem.MIC_PERMISSION -> MicPermissionCard(tick)
            SettingsItem.VOICE_OUTPUT -> VoiceOutputCard()
            SettingsItem.VOICE_STYLE -> VoiceStyleCard()
            SettingsItem.SPEECH_ENGINE -> SpeechEngineCard()
            SettingsItem.LISTEN_DISTANCE -> ListenDistanceCard()
            SettingsItem.BARGE_IN -> BargeInCard()
            SettingsItem.TRANSCRIPT -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                TranscriptCard()
                RolesCard()
            }
            SettingsItem.DEFAULT_ASSISTANT -> DefaultAssistantCard(tick)
            SettingsItem.WAKE_WORD -> WakeWordCard(tick)
            SettingsItem.OVERLAY_ORB -> OverlayOrbCard(tick)
            SettingsItem.QUICK_ACCESS -> QuickAccessSection(tick)
            SettingsItem.ACCESSIBILITY_PERMISSION -> AccessibilityPermissionCard(tick)
            SettingsItem.NOTIFICATION_ACCESS -> NotificationAccessCard(tick)
            SettingsItem.BRIDGE -> BridgeSection()
            else -> itemRow(item, inSearch = false)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            if (event is UiEvent.Message) snackbarHostState.showSnackbar(event.text)
        }
    }

    val haze = remember { HazeState() }
    Scaffold(
        topBar = {
            AcrylicTopBar(haze, tr(page?.title ?: category?.title ?: "Ajustes")) {
                when {
                    page != null -> page = null
                    category != null -> category = null
                    else -> onBack()
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val scroll = remember(page, category) { ScrollState(0) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .haze(haze)
                .verticalScroll(scroll)
                .padding(padding)
                .padding(start = Spacing.screenMargin, end = Spacing.screenMargin, top = Spacing.md, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            when (page) {
                null -> if (category == null) {
                    SettingsLanding(
                        query = query,
                        onQueryChange = { query = it },
                        setup = setup,
                        onSetupAction = ::onSetupAction,
                        onOpenCategory = { openCategory(it, false) },
                        onOpenGuide = onOpenGuide,
                        searchRow = { itemRow(it, inSearch = true) },
                    )
                } else {
                    CategoryPage(
                        category = category!!,
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                        row = { itemRow(it, inSearch = false) },
                        card = { itemCard(it) },
                    )
                }
                SettingsPage.CLAUDE -> SectionCard(title = "Anthropic", icon = ZIcons.Auto) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        OutlinedTextField(
                            value = draft.apiKey,
                            onValueChange = { value -> viewModel.edit { it.copy(apiKey = value) } },
                            label = { Text("API key") },
                            placeholder = { Text("sk-ant-…") },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showKey) tr("Ocultar") else tr("Mostrar"),
                                    )
                                }
                            },
                            supportingText = {
                                Text(tr("Opcional. Vacía: el chat usa Claude Code de la Terminal. Si la pones, se guarda cifrada."))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = draft.systemPrompt,
                            onValueChange = { value -> viewModel.edit { it.copy(systemPrompt = value) } },
                            label = { Text(tr("Prompt del sistema (personalidad)")) },
                            minLines = 4,
                            maxLines = 12,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(onClick = { viewModel.restoreDefaultPrompt() }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(tr("Restaurar personalidad por defecto"))
                        }
                    }
                }
                SettingsPage.MODEL -> SectionCard(title = tr("Modelo"), icon = ZIcons.Auto) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        OutlinedTextField(
                            value = draft.model,
                            onValueChange = { value -> viewModel.edit { it.copy(model = value) } },
                            label = { Text(tr("ID del modelo")) },
                            singleLine = true,
                            supportingText = { Text(tr("Por defecto: {0}", AppSettings.DEFAULT_MODEL)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            MODEL_SUGGESTIONS.forEach { model ->
                                FilterChip(
                                    selected = draft.model == model,
                                    onClick = { viewModel.edit { it.copy(model = model) } },
                                    label = { Text(model) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                )
                            }
                        }
                    }
                }
                SettingsPage.FREE_AI -> FreeAiSection(draft = draft, onEdit = viewModel::edit)
                SettingsPage.PHONE_AI -> PhoneAiSection(engine = draft.engine) {
                    viewModel.edit { it.copy(engine = FreeProvider.LOCAL.id) }
                    viewModel.save()
                }
                SettingsPage.APPEARANCE -> SectionCard {
                    SwitchRow(
                        title = tr("Búsqueda web activada por defecto"),
                        subtitle = FeatureExclusions.webSearchSubtitle(),
                        checked = draft.webSearchEnabled,
                        onCheckedChange = { value -> viewModel.edit { it.copy(webSearchEnabled = value) } },
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = tr("Tema oscuro"),
                        subtitle = tr("Cambia el fondo de la app."),
                        checked = draft.darkTheme,
                        onCheckedChange = { value -> viewModel.edit { it.copy(darkTheme = value) } },
                    )
                }
                SettingsPage.BACKGROUND -> BackgroundSection()
                SettingsPage.APP_CONTROL -> {
                    AppControlSection()
                    SensitiveAppsSection()
                }
                SettingsPage.MESSAGES -> MessagingSection(draft = draft, onEdit = viewModel::edit, onOpenMessages = onOpenMessages)
                SettingsPage.MODS, SettingsPage.EXTENSIONS, SettingsPage.CONNECTIONS, SettingsPage.PENDING, SettingsPage.MEMORY -> Unit
                SettingsPage.LANGUAGE -> languageSection()
                SettingsPage.AI_CONTEXT -> aiContextSection()
                SettingsPage.BACKUP -> backupSection()
                SettingsPage.STORAGE -> StorageSection()
                SettingsPage.ABOUT -> updateSection()
            }

            if (page?.editable == true) {
                Button(
                    onClick = { viewModel.save() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(tr("Guardar"))
                }
            }
        }
    }
}

/** Fila con interruptor. Toda la fila responde al toque; el interruptor solo muestra el estado. */
@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) MutedText(subtitle)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
