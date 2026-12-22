package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.common.AcrylicTopBar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.compose.foundation.layout.fillMaxSize
import com.dremarc.zafiro.i18n.tr
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showKey by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    BackHandler(enabled = page != null) { page = null }

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            if (event is UiEvent.Message) snackbarHostState.showSnackbar(event.text)
        }
    }

    val haze = remember { HazeState() }
    Scaffold(
        topBar = { AcrylicTopBar(haze, tr(page?.title ?: "Ajustes")) { if (page == null) onBack() else page = null } },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        // Cada página recuerda su propio desplazamiento y empieza arriba.
        val scroll = remember(page) { ScrollState(0) }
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
                null -> SettingsMenu(
                    darkTheme = draft.darkTheme,
                    onDarkThemeChange = { value ->
                        viewModel.edit { it.copy(darkTheme = value) }
                        viewModel.save()
                    },
                    onOpen = {
                        when (it) {
                            SettingsPage.MODS -> onOpenMods()
                            SettingsPage.EXTENSIONS -> onOpenExtensions()
                            SettingsPage.CONNECTIONS -> onOpenConnections()
                            SettingsPage.PENDING -> onOpenPending()
                            SettingsPage.MEMORY -> onOpenMemory()
                            else -> page = it
                        }
                    },
                )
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
                SettingsPage.APPEARANCE -> SectionCard {
                    SwitchRow(
                        title = tr("Búsqueda web activada por defecto"),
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
                SettingsPage.VOICE -> VoiceAssistantSection()
                SettingsPage.BACKGROUND -> BackgroundSection()
                SettingsPage.APP_CONTROL -> AppControlSection()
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
