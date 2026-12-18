package com.dremarc.zafiro.ui.chat.components

import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import com.dremarc.zafiro.ui.common.GlassSheet
import com.dremarc.zafiro.ui.common.pressScale
import com.dremarc.zafiro.ui.theme.Glow
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.Motion
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.dremarc.zafiro.ui.common.acrylic
import com.dremarc.zafiro.ui.common.acrylicBorder
import com.dremarc.zafiro.ui.theme.GoldGradient
import com.dremarc.zafiro.ui.theme.OnGold
import com.dremarc.zafiro.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState

/** Capacidad del chat que se enciende o apaga. */
private class Tool(val label: String, val icon: ImageVector, val active: Boolean, val onChange: (Boolean) -> Unit)

/**
 * Panel acrílico flotante: texto arriba; abajo adjuntar, modelo, voz y enviar.
 * Las herramientas viven en la hoja del botón +; solo las encendidas ocupan sitio.
 */
@Composable
fun Composer(
    haze: HazeState,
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
        Tool(tr("Extensiones"), Icons.Filled.Extension, extensionsEnabled, onToggleExtensions),
    )
    val shape = MaterialTheme.shapes.extraLarge

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Scaffold no aplica insets al bottomBar. union toma el mayor (teclado o barra de gestos) sin sumarlos.
            .windowInsetsPadding(
                WindowInsets.ime
                    .union(WindowInsets.navigationBars)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Column(
            Modifier.fillMaxWidth().acrylic(haze, shape).border(acrylicBorder(), shape)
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
                        InputChip(
                            selected = false,
                            onClick = { onRemoveAttachment(index) },
                            label = { Text(attachment.name, maxLines = 1) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = tr("Quitar adjunto"), modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }
            }

            TextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = { Text(tr("Pregunta a Z4firo…"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                maxLines = 6,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { sheetOpen = true }) {
                    Icon(Icons.Filled.Add, contentDescription = tr("Adjuntar y herramientas"))
                }
                Box(Modifier.weight(1f)) { modelSelector() }
                IconButton(onClick = onMicClick) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = if (isListening) tr("Detener dictado") else tr("Dictar por voz"),
                        tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onOpenVoice != null) {
                    IconButton(onClick = onOpenVoice) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = tr("Asistente de voz"), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (isStreaming) {
                    GoldButton(Icons.Filled.Stop, tr("Detener respuesta"), enabled = true, onClick = onStop)
                } else {
                    GoldButton(Icons.Filled.ArrowUpward, tr("Enviar"), enabled = canSend, onClick = onSend)
                }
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

/**
 * Botón redondo con degradado y halo dorados. Al activarse crece con un muelle; el icono cambia
 * con un fundido. Apagado queda en gris. Área táctil de 48 dp.
 */
@Composable
private fun GoldButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val reduce = LocalReduceMotion.current
    val ready by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = if (reduce) tween(Motion.Short) else Motion.settle(),
        label = "sendReady",
    )
    Box(
        Modifier.size(48.dp).padding(2.dp)
            .graphicsLayer {
                val grow = 0.9f + 0.1f * ready
                scaleX = grow
                scaleY = grow
            }
            .pressScale(source)
            .drawBehind {
                if (ready > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Glow.gold.copy(alpha = Glow.strong * ready), Color.Transparent),
                            radius = size.maxDimension,
                        ),
                        radius = size.maxDimension,
                    )
                }
            }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .drawBehind { drawRect(GoldGradient, alpha = ready) }
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = { fadeIn(tween(Motion.Short)) togetherWith fadeOut(tween(Motion.Instant)) },
            label = "sendIcon",
        ) { current ->
            Icon(
                current,
                contentDescription = label,
                tint = if (enabled) OnGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp),
            )
        }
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
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
