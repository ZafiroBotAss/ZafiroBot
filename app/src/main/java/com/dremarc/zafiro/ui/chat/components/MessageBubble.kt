package com.dremarc.zafiro.ui.chat.components

import com.dremarc.zafiro.ui.theme.ReadingFont
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import com.dremarc.zafiro.i18n.tr
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import com.dremarc.zafiro.domain.whatsapp.ReplyPart
import com.dremarc.zafiro.domain.whatsapp.parseReply
import com.dremarc.zafiro.domain.chat.StreamActivity
import com.dremarc.zafiro.ui.common.EngineLogo
import com.dremarc.zafiro.ui.common.engineNamed
import com.dremarc.zafiro.ui.common.neonGlow
import com.dremarc.zafiro.ui.theme.Glow
import com.dremarc.zafiro.ui.theme.SapphireGradient
import com.dremarc.zafiro.ui.theme.OnSapphire
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.AttachmentInfo
import com.dremarc.zafiro.domain.model.AttachmentKind
import com.dremarc.zafiro.domain.model.WebSource
import com.dremarc.zafiro.ui.common.copyToClipboard
import com.dremarc.zafiro.ui.common.openUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.vector.ImageVector
import com.dremarc.zafiro.data.usage.UsageRecord
import com.dremarc.zafiro.domain.model.modelLabel
import com.dremarc.zafiro.ui.usage.formatTokens

/** Mensaje del usuario: burbuja compacta alineada a la derecha, con esquina pequeña donde nace. */
@Composable
fun UserMessage(
    text: String,
    attachments: List<AttachmentInfo>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                attachments.forEach { AttachmentCard(it) }
            }
        }
        if (text.isNotBlank()) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = OnSapphire,
                modifier = Modifier
                    .neonGlow(Glow.soft * 0.6f, 0.7f)
                    .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                    .background(SapphireGradient)
                    .widthIn(max = 320.dp)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
    }
}

/** Respuesta del asistente: texto a ancho completo, sin burbuja, para leer cómodamente. */
@Composable
fun AssistantMessage(
    text: String,
    sources: List<WebSource>,
    imagePath: String?,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSaveImage: (String) -> Unit,
    usage: UsageRecord? = null,
    whatsApp: WhatsAppActions = WhatsAppActions(),
    activity: StreamActivity? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (imagePath != null) {
            GeneratedImage(imagePath)
        }
        if (text.isNotBlank()) {
            if (isStreaming) {
                ReadingText("$text ▍")
            } else {
                // Los bloques de WhatsApp se muestran como tarjeta de envío, no como código.
                remember(text) { parseReply(text) }.forEach { part ->
                    when (part) {
                        is ReplyPart.Prose -> ReadingText(part.text)
                        is ReplyPart.Send -> WhatsAppCard(part.proposal, whatsApp)
                    }
                }
            }
        } else if (isStreaming && imagePath == null && activity == null) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        if (isStreaming && activity != null) {
            ThinkingIndicator(activity)
        }
        if (sources.isNotEmpty()) {
            SourceChips(sources = sources, onOpen = { openUrl(context, it.url) })
        }
        usage?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineLogo(engineNamed(it.source), size = 24.dp)
                Text(
                    tr(
                        "{0} · {1} entrada · {2} salida",
                        modelLabel(it.model), formatTokens(it.totalInput), formatTokens(it.output),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isStreaming) {
            Row {
                MessageAction(Icons.Filled.ContentCopy, tr("Copiar mensaje")) { copyToClipboard(context, text) }
                MessageAction(
                    icon = if (isSpeaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                    label = if (isSpeaking) tr("Detener lectura") else tr("Leer en voz alta"),
                    onClick = if (isSpeaking) onStopSpeaking else onSpeak,
                )
                if (imagePath != null) {
                    MessageAction(Icons.Filled.Download, tr("Guardar imagen")) { onSaveImage(imagePath) }
                }
            }
        }
    }
}

/**
 * Acción discreta: icono pequeño, pero sin tamaño fijo para que IconButton mantenga
 * el área táctil mínima de 48 dp.
 */
@Composable
private fun MessageAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SourceChips(
    sources: List<WebSource>,
    onOpen: (WebSource) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sources.forEach { source ->
            AssistChip(
                onClick = { onOpen(source) },
                label = {
                    Text(text = source.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
    }
}

/** Adjunto enviado: tarjeta con el tipo y el nombre, encima del mensaje. */
@Composable
private fun AttachmentCard(info: AttachmentInfo) {
    val icon = when (info.kind) {
        AttachmentKind.IMAGE -> Icons.Filled.ImageIcon
        AttachmentKind.PDF -> Icons.Filled.PictureAsPdf
        AttachmentKind.TEXT -> Icons.Filled.Description
    }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            modifier = Modifier.width(112.dp).height(96.dp).padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = info.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** El texto de las respuestas va en serif, como en un libro; el código mantiene su letra. */
@Composable
private fun ReadingText(text: String) {
    val type = MaterialTheme.typography
    MaterialTheme(
        typography = type.copy(
            bodyLarge = type.bodyLarge.copy(
                fontFamily = ReadingFont, fontSize = 17.sp, lineHeight = 27.sp, fontFeatureSettings = "lnum",
            ),
        ),
    ) {
        MarkdownText(text = text)
    }
}

@Composable
private fun GeneratedImage(path: String) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        }
    }
    bitmap?.let { image ->
        Image(
            bitmap = image,
            contentDescription = tr("Imagen generada"),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large),
        )
    }
}
