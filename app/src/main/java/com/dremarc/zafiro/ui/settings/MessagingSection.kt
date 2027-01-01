package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing

@Composable
internal fun MessagingSection(
    draft: AppSettings,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onOpenMessages: () -> Unit,
) {
    var showToken by remember { mutableStateOf(false) }
    SectionCard(title = "Telegram", icon = ZIcons.Send) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(
                value = draft.telegramToken,
                onValueChange = { value -> onEdit { it.copy(telegramToken = value) } },
                label = { Text(tr("Token del bot")) },
                placeholder = { Text("123456:ABC…") },
                singleLine = true,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showToken) tr("Ocultar") else tr("Mostrar"),
                        )
                    }
                },
                supportingText = { Text(tr("Se guarda cifrado. Créalo con @BotFather en Telegram.")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.telegramChatId,
                onValueChange = { value -> onEdit { it.copy(telegramChatId = value) } },
                label = { Text(tr("Chat por defecto")) },
                singleLine = true,
                supportingText = { Text(tr("ID numérico del chat que recibe los mensajes sin destinatario.")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.telegramContacts,
                onValueChange = { value -> onEdit { it.copy(telegramContacts = value) } },
                label = { Text(tr("Contactos")) },
                minLines = 3,
                maxLines = 8,
                supportingText = { Text(tr("Uno por línea: nombre=id del chat. Ejemplo: ana=123456789")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = onOpenMessages, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Abrir mensajes por voz"))
            }
        }
    }
}
