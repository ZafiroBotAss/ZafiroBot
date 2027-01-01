package com.dremarc.zafiro.ui.settings

import androidx.compose.ui.platform.LocalContext
import com.dremarc.zafiro.data.voice.VoskDownloader
import com.dremarc.zafiro.system.AllowedAppsStore
import com.dremarc.zafiro.data.voice.VoskState
import com.dremarc.zafiro.wake.WakeWord
import com.dremarc.zafiro.data.voice.SpeechChoiceStore
import com.dremarc.zafiro.data.voice.SpeechChoice
import com.dremarc.zafiro.system.QuickAccess
import android.provider.Settings
import com.dremarc.zafiro.system.BackgroundSystem
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.welcome.WelcomeTexts
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing

@Immutable
internal data class SetupList(val items: List<SetupItem>) {
    val done: Int get() = items.count { it.done }
}

@Composable
internal fun SettingsCategory.icon(): ImageVector = when (this) {
    SettingsCategory.VOICE -> ZIcons.Mic
    SettingsCategory.ASSISTANT -> ZIcons.Gem
    SettingsCategory.AI -> ZIcons.Auto
    SettingsCategory.PRIVACY -> Icons.Filled.Lock
    SettingsCategory.CONNECTIONS -> Icons.Filled.Link
    SettingsCategory.ADVANCED -> Icons.Filled.Tune
}

@Composable
internal fun SettingsItem.icon(): ImageVector = pageOf(this)?.icon?.invoke() ?: when (this) {
    SettingsItem.CLOUD_PRIVACY -> ZIcons.Wave
    SettingsItem.DARK_THEME -> ZIcons.Settings
    else -> placeOf(this).category.icon()
}

@Composable
internal fun SettingsLanding(
    query: String,
    onQueryChange: (String) -> Unit,
    setup: SetupList,
    onSetupAction: (SetupStep) -> Unit,
    onOpenCategory: (SettingsCategory) -> Unit,
    onOpenGuide: () -> Unit,
    searchRow: @Composable (SettingsItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.screenMargin)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text(tr("Buscar en Ajustes")) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Borrar búsqueda"))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (query.isNotBlank()) {
            val translate: (String) -> String = { tr(it) }
            val results = remember(query) { searchSettings(query, translate) }
            if (results.isEmpty()) {
                MutedText(tr("No hay ajustes con ese nombre."))
            } else {
                RowsCard {
                    results.forEachIndexed { index, item ->
                        if (index > 0) RowDivider()
                        searchRow(item)
                    }
                }
            }
        } else {
            GuideRow(onOpenGuide)
            // Con todo configurado la tarjeta no aporta nada: solo aparece si falta algún paso.
            if (setup.done < setup.items.size) SetupCard(setup, onSetupAction)
            RowsCard {
                SettingsCategory.entries.forEachIndexed { index, category ->
                    if (index > 0) RowDivider()
                    MenuRow(
                        icon = category.icon(),
                        title = tr(category.title),
                        summary = tr(category.summary),
                        onClick = { onOpenCategory(category) },
                    )
                }
            }
        }
    }
}

/** Pantalla 8: primera fila de Ajustes, destacada. Vuelve a mostrar la lista «Primeros pasos» en 0 de 4. */
@Composable
private fun GuideRow(onClick: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        MenuRow(
            icon = Icons.Filled.Flag,
            title = tr(WelcomeTexts.SETTINGS_TITLE),
            summary = tr(WelcomeTexts.SETTINGS_SUBTITLE),
            onClick = onClick,
        )
    }
}

@Composable
private fun SetupCard(setup: SetupList, onAction: (SetupStep) -> Unit) {
    SectionCard(title = tr("Para empezar"), icon = ZIcons.Gem) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (setup.done == setup.items.size) {
                SetupLine(done = true, title = tr("Todo listo para empezar."), why = null)
            } else {
                MutedText(tr("{0} de {1} listos. Cada paso tiene un botón.", setup.done, setup.items.size))
                setup.items.forEach { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SetupLine(done = item.done, title = tr(item.step.title), why = tr(item.step.why))
                        if (!item.done) {
                            OutlinedButton(
                                onClick = { onAction(item.step) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { Text(tr(item.step.action)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupLine(done: Boolean, title: String, why: String?) {
    val state = if (done) tr("Listo") else tr("Falta")
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = state },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(
            imageVector = if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (why != null) MutedText(why)
        }
        if (why != null) {
            Text(
                state,
                style = MaterialTheme.typography.labelLarge,
                color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CategoryPage(
    category: SettingsCategory,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    row: @Composable (SettingsItem) -> Unit,
    card: @Composable (SettingsItem) -> Unit,
) {
    val layout = SETTINGS_CATALOG.getValue(category)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        if (category == SettingsCategory.VOICE) VoiceIntroNote()
        ItemList(layout.primary, row, card)
        if (layout.advanced.isNotEmpty()) {
            MoreOptionsToggle(expanded, layout.advanced.size, onExpandedChange)
            if (expanded) ItemList(layout.advanced, row, card)
        }
    }
}

@Composable
private fun ItemList(
    items: List<SettingsItem>,
    row: @Composable (SettingsItem) -> Unit,
    card: @Composable (SettingsItem) -> Unit,
) {
    val runs = remember(items) {
        items.fold(mutableListOf<MutableList<SettingsItem>>()) { acc, item ->
            val last = acc.lastOrNull()
            val isCard = item.kind == ItemKind.CARD
            if (last != null && !isCard && last.first().kind != ItemKind.CARD) last.add(item) else acc.add(mutableListOf(item))
            acc
        }.map { it.toList() }
    }
    runs.forEach { run ->
        if (run.first().kind == ItemKind.CARD) {
            card(run.first())
        } else {
            RowsCard {
                run.forEachIndexed { index, item ->
                    if (index > 0) RowDivider()
                    row(item)
                }
            }
        }
    }
}

@Composable
private fun MoreOptionsToggle(expanded: Boolean, count: Int, onChange: (Boolean) -> Unit) {
    val state = if (expanded) tr("Abierto") else tr("Cerrado")
    RowsCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button) { onChange(!expanded) }
                .semantics { stateDescription = state }
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("Más opciones"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                MutedText(if (expanded) tr("Toca para ocultar") else tr("{0} ajustes más", count))
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
            )
        }
    }
}

@Composable
internal fun rememberSetupList(tick: Int): SetupList {
    val context = LocalContext.current
    val voskState by remember { VoskDownloader.shared(context) }.state.collectAsState()
    val allowed by remember { AllowedAppsStore.get(context) }.allowed.collectAsState()
    val appControlInUse = allowed.isNotEmpty()
    val voskReady = voskState == VoskState.Ready
    return remember(tick, voskReady, appControlInUse) {
        val offlineNeeded = WakeWord.isEnabled(context) ||
            SpeechChoiceStore(context).choice == SpeechChoice.VOSK
        SetupList(
            setupChecklist(
                SetupState(
                    microphone = hasMicrophone(context),
                    assistant = QuickAccess.isAssistant(context),
                    overlay = Settings.canDrawOverlays(context),
                    offlineVoiceNeeded = offlineNeeded,
                    offlineVoiceReady = voskReady,
                    appControlInUse = appControlInUse,
                    accessibility = BackgroundSystem.accessibilityOn(context),
                )
            )
        )
    }
}
