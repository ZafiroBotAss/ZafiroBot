package com.dremarc.zafiro.ui.chat.components

import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.ui.theme.Spacing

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
    modelSelector: @Composable () -> Unit = {},
) {
    var attachMenuOpen by remember { mutableStateOf(false) }
    val canSend = draft.isNotBlank() || attachments.isNotEmpty()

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
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            // Fijo a la izquierda: los demás chips se desplazan.
            modelSelector()
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = webSearchEnabled,
                    onClick = { onToggleWebSearch(!webSearchEnabled) },
                    label = { Text(tr("Búsqueda web")) },
                    leadingIcon = {
                        Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
                FilterChip(
                    selected = googleEnabled,
                    onClick = { onToggleGoogle(!googleEnabled) },
                    label = { Text(tr("Mi Google")) },
                    leadingIcon = {
                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
                FilterChip(
                    selected = extensionsEnabled,
                    onClick = { onToggleExtensions(!extensionsEnabled) },
                    label = { Text(tr("Extensiones")) },
                    leadingIcon = {
                        Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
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

        // Cápsula única con borde suave, como las tarjetas: más sitio para la conversación.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(Modifier.padding(bottom = 4.dp)) {
                    IconButton(onClick = { attachMenuOpen = true }) {
                        Icon(Icons.Filled.Add, contentDescription = tr("Adjuntar"))
                    }
                    DropdownMenu(expanded = attachMenuOpen, onDismissRequest = { attachMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(tr("Imagen de la galería")) },
                            leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                            onClick = {
                                attachMenuOpen = false
                                onAttachGallery()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Hacer una foto")) },
                            leadingIcon = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                            onClick = {
                                attachMenuOpen = false
                                onAttachCamera()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("PDF o archivo de texto")) },
                            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                            onClick = {
                                attachMenuOpen = false
                                onAttachDocument()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Generar imagen (/imagine)")) },
                            leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                            enabled = !isGeneratingImage,
                            onClick = {
                                attachMenuOpen = false
                                onImageClick()
                            },
                        )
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
                    modifier = Modifier.weight(1f),
                )

                IconButton(onClick = onMicClick, modifier = Modifier.padding(bottom = 4.dp)) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = if (isListening) tr("Detener dictado") else tr("Dictar por voz"),
                        tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (isStreaming) {
                    FilledIconButton(onClick = onStop, modifier = Modifier.padding(4.dp)) {
                        Icon(Icons.Filled.Stop, contentDescription = tr("Detener respuesta"))
                    }
                } else {
                    FilledIconButton(onClick = onSend, enabled = canSend, modifier = Modifier.padding(4.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = tr("Enviar"))
                    }
                }
            }
        }
    }
}
