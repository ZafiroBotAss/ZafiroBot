package com.dremarc.zafiro.ui.chat.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.whatsapp.WaChat
import com.dremarc.zafiro.domain.whatsapp.WaProposal
import com.dremarc.zafiro.domain.whatsapp.findReplyChat
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.SapphireGradient
import com.dremarc.zafiro.ui.theme.OnSapphire
import com.dremarc.zafiro.ui.theme.Spacing

/** Lo que la tarjeta necesita de WhatsApp: chats con respuesta rápida y cómo responderlos. */
class WhatsAppActions(
    val chats: List<WaChat> = emptyList(),
    /** Devuelve false si la notificación ya no admite respuesta. */
    val reply: (chatId: String, text: String) -> Boolean = { _, _ -> false },
)

private enum class CardState { PENDING, PASSED, OPENED, DISMISSED }

private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/** Abre WhatsApp con [text] preparado; allí se elige el contacto y se pulsa enviar. */
private fun shareToWhatsApp(context: Context, text: String): Boolean = WHATSAPP_PACKAGES.any { name ->
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(name).putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/**
 * Tarjeta de envío: destinatario, texto editable y Cancelar / Enviar. Si hay una notificación activa de
 * ese contacto se responde desde ella (tras confirmar); si no, se abre WhatsApp y el usuario envía.
 */
@Composable
fun WhatsAppCard(proposal: WaProposal, actions: WhatsAppActions) {
    val context = LocalContext.current
    var text by rememberSaveable(proposal) { mutableStateOf(proposal.message) }
    var state by rememberSaveable(proposal) { mutableStateOf(CardState.PENDING) }
    var error by remember { mutableStateOf<String?>(null) }
    // Chat y texto exactos que se confirman: es lo único que se envía.
    var confirm by remember { mutableStateOf<Pair<WaChat, String>?>(null) }
    val target = findReplyChat(actions.chats, proposal.to)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Icon(Icons.Filled.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(tr("Mensaje de WhatsApp"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        tr("Para: {0}", target?.title ?: proposal.to.ifBlank { tr("lo eliges en WhatsApp") }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (state) {
                CardState.PENDING -> {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        maxLines = 10,
                    )
                    Text(
                        if (target != null) {
                            tr("Se responde desde la notificación, tras confirmar.")
                        } else {
                            tr("Se abre WhatsApp: elige el contacto y pulsa enviar allí.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PillButton(tr("Cancelar"), Modifier.weight(1f)) { state = CardState.DISMISSED }
                        PillButton(
                            if (target != null) tr("Enviar") else tr("Abrir WhatsApp"),
                            Modifier.weight(1f),
                            primary = true,
                            enabled = text.isNotBlank(),
                        ) {
                            error = null
                            if (target != null) {
                                confirm = target to text.trim()
                            } else if (shareToWhatsApp(context, text.trim())) {
                                state = CardState.OPENED
                            } else {
                                error = tr("WhatsApp no está instalado.")
                            }
                        }
                    }
                }
                CardState.PASSED, CardState.OPENED -> {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            if (state == CardState.PASSED) {
                                tr("Pasado a WhatsApp. Confirma allí que salió.")
                            } else {
                                tr("Abierto en WhatsApp. Se envía cuando lo pulses allí.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    TextButton(onClick = { state = CardState.PENDING }) { Text(tr("Preparar otra vez")) }
                }
                CardState.DISMISSED -> {
                    Text(tr("Descartado."), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { state = CardState.PENDING }) { Text(tr("Recuperar")) }
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
    }

    confirm?.let { (chat, body) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(tr("¿Enviar a {0}?", chat.title)) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (actions.reply(chat.id, body)) {
                        state = CardState.PASSED
                    } else {
                        error = tr("No se pudo enviar: abre el chat en WhatsApp.")
                    }
                }) { Text(tr("Enviar")) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr("Cancelar")) } },
        )
    }
}

@Composable
private fun PillButton(label: String, modifier: Modifier, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(CircleShape)
            .then(
                if (primary && enabled) Modifier.background(SapphireGradient)
                else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (primary && enabled) OnSapphire else MaterialTheme.colorScheme.onSurface,
        )
    }
}
