package com.dremarc.zafiro.ui.chat.components

import com.dremarc.zafiro.ui.common.pencilCircle
import com.dremarc.zafiro.ui.common.pencilBox
import com.dremarc.zafiro.ui.anim.ActionButton
import com.dremarc.zafiro.ui.anim.ActionMode
import com.dremarc.zafiro.ui.anim.actionModeFor
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.common.GlassSheet
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.dremarc.zafiro.ui.common.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.Spacing

/** Capacidad del chat que se enciende o apaga. */
private class Tool(val label: String, val icon: ImageVector, val active: Boolean, val onChange: (Boolean) -> Unit)

@Composable
fun Composer(
    draft: String,
    onDraftChange: (String) -> Unit,
    attachments: List<Attachment>,
    onRemoveAttachment: (Int) -> Unit,
    webSearchEnabled: Boolean,
    onToggleWebSearch: (Boolean) -> Unit,
    googleEnabled: Boolean,
    onToggleGoogle: (Boolean) -> Unit,
    isStreaming: Boolean,
    isGeneratingImage: Boolean,
    isListening: Boolean,
    onAttachGallery: () -> Unit,
    onAttachCamera: () -> Unit,
    onAttachDocument: () -> Unit,
    onMicClick: () -> Unit,
    onImageClick: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    extensionsEnabled: Boolean = false,
    onToggleExtensions: (Boolean) -> Unit = {},
    onOpenVoice: (() -> Unit)? = null,
    modelSelector: @Composable () -> Unit = {},
) {
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val canSend = draft.isNotBlank() || attachments.isNotEmpty()
    val tools = listOf(
        Tool(tr("Búsqueda web"), Icons.Filled.Language, webSearchEnabled, onToggleWebSearch),
        Tool(tr("Mi Google"), Icons.Filled.Email, googleEnabled, onToggleGoogle),
        Tool(tr("Extensiones"), ZIcons.Apps, extensionsEnabled, onToggleExtensions),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.ime
                    .union(WindowInsets.navigationBars)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(horizontal = Spacing.screenMargin, vertical = Spacing.sm),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .pencilBox(Arena.textPrimary, Arena.card)
                .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        ) {
            val active = tools.filter { it.active }
            if (active.isNotEmpty() || attachments.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    active.forEach { tool ->
                        InputChip(
                            selected = true,
                            onClick = { tool.onChange(false) },
                            label = { Text(tool.label) },
                            leadingIcon = { Icon(tool.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = tr("Apagar"), modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                    attachments.forEachIndexed { index, attachment ->
                        val chip: @Composable () -> Unit = {
                            InputChip(
                                selected = false,
                                onClick = { onRemoveAttachment(index) },
                                label = { Text(attachment.name, maxLines = 1) },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = tr("Quitar adjunto"), modifier = Modifier.size(16.dp))
                                },
                            )
                        }
                        if (attachment is Attachment.Image) {
                            // Foto: miniatura de 72 dp con la «x» para quitarla (pulsar la miniatura la quita).
                            PendingImageThumb(
                                image = attachment,
                                onRemove = { onRemoveAttachment(index) },
                                fallback = chip,
                            )
                        } else {
                            chip()
                        }
                    }
                }
            }

            TextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = {
                    Text(
                        tr("Pregunta a Zafiro…"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Arena.textSecondary,
                    )
                },
                maxLines = 6,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Arena.textPrimary,
                    unfocusedTextColor = Arena.textPrimary,
                    cursorColor = Arena.accentFilled,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { sheetOpen = true }) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = tr("Adjuntar y herramientas"),
                        tint = Arena.textSecondary,
                    )
                }
                Box(Modifier.weight(1f)) { modelSelector() }
                if (onOpenVoice != null) {
                    IconButton(
                        onClick = onOpenVoice,
                        modifier = Modifier.size(44.dp).pencilCircle(Arena.accentText, width = 1.6.dp),
                    ) {
                        Icon(ZIcons.Wave, contentDescription = tr("Asistente de voz"), tint = Arena.accentText)
                    }
                }
                val mode = actionModeFor(isStreaming, canSend)
                ActionButton(
                    mode = mode,
                    listening = isListening,
                    enabled = true,
                    onClick = when (mode) {
                        ActionMode.Stop -> onStop
                        ActionMode.Send -> onSend
                        ActionMode.Mic -> onMicClick
                    },
                    contentDescription = when (mode) {
                        ActionMode.Stop -> tr("Detener respuesta")
                        ActionMode.Send -> tr("Enviar")
                        ActionMode.Mic -> if (isListening) tr("Detener dictado") else tr("Dictar por voz")
                    },
                )
            }
        }
    }

    if (sheetOpen) {
        ToolSheet(
            tools = tools,
            canGenerate = !isGeneratingImage,
            onAttachGallery = onAttachGallery,
            onAttachCamera = onAttachCamera,
            onAttachDocument = onAttachDocument,
            onImageClick = onImageClick,
            onDismiss = { sheetOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolSheet(
    tools: List<Tool>,
    canGenerate: Boolean,
    onAttachGallery: () -> Unit,
    onAttachCamera: () -> Unit,
    onAttachDocument: () -> Unit,
    onImageClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(onDismiss = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                val tile = Modifier.weight(1f)
                AttachTile(Icons.Filled.Image, tr("Galería"), tile) { onDismiss(); onAttachGallery() }
                AttachTile(Icons.Filled.PhotoCamera, tr("Cámara"), tile) { onDismiss(); onAttachCamera() }
                AttachTile(Icons.Filled.Description, tr("Archivo"), tile) { onDismiss(); onAttachDocument() }
                AttachTile(Icons.Filled.AutoAwesome, tr("Crear imagen"), tile, canGenerate) { onDismiss(); onImageClick() }
            }
            Spacer(Modifier.heightIn(min = Spacing.xs))
            tools.forEach { tool ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .toggleable(value = tool.active, role = Role.Switch) { enable ->
                            tool.onChange(enable)
                            onDismiss()
                        }
                        .heightIn(min = 56.dp).padding(horizontal = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(tool.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(tool.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = tool.active, onCheckedChange = null)
                }
            }
        }
    }
}

@Composable
private fun AttachTile(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.pencilBox(Arena.textSecondary, seed = label.length),
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        contentColor = Arena.textPrimary,
    ) {
        Column(
            Modifier.heightIn(min = 84.dp).padding(horizontal = 2.dp, vertical = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}
