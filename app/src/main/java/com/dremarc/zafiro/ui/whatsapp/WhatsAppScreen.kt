package com.dremarc.zafiro.ui.whatsapp

import com.dremarc.zafiro.ui.common.AcrylicTopBar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.AlertDialog
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.dremarc.zafiro.ui.common.Scaffold
import androidx.compose.material3.Surface
import com.dremarc.zafiro.ui.common.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.whatsapp.WaChat
import com.dremarc.zafiro.data.whatsapp.WhatsAppController
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.IconBadge
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing

private const val VISIBLE_MESSAGES = 6

@Composable
fun WhatsAppScreen(whatsApp: WhatsAppController, onBack: () -> Unit) {
    val state by whatsApp.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var hasAccess by remember { mutableStateOf(whatsApp.hasAccess()) }
    // Chat y texto exactos que se confirman: es lo único que se envía.
    var confirming by remember { mutableStateOf<Pair<WaChat, String>?>(null) }

    // Al volver de los ajustes del sistema se vuelve a comprobar el permiso.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = whatsApp.hasAccess()
        if (hasAccess) whatsApp.refresh()
    }

    // Misma estructura que ScreenColumn, con imePadding para que el campo de respuesta no quede tapado por el teclado.
    val haze = remember { HazeState() }
    Scaffold(
        topBar = { AcrylicTopBar(haze, "WhatsApp", onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .haze(haze)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            SectionCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    IconBadge(Icons.Filled.Forum)
                    Text(
                        tr("Leer mensajes de las notificaciones"),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = state.enabled, onCheckedChange = whatsApp::setEnabled)
                }
                MutedText(
                    tr(
                        "Los mensajes se guardan solo en este teléfono. Solo van a Claude cuando pulsas Resumir o Redactar. " +
                            "Nada se envía sin tu confirmación.",
                    ),
                )
            }
            if (!state.enabled) return@Column

            SavedMessagesSection(whatsApp, state.saved.count, state.saved.oldestAt, state.localAi)

            if (!hasAccess) {
                SectionCard {
                    Text(
                        tr("Falta el acceso a notificaciones. Actívalo para Zafiro."),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(
                        onClick = { open(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(tr("Dar acceso a notificaciones")) }
                    MutedText(
                        tr("Si el interruptor aparece bloqueado, abre la información de la app y permite los ajustes restringidos."),
                    )
                    TextButton(onClick = { open(context, appInfo(context)) }) { Text(tr("Información de la app")) }
                }
                return@Column
            }

            state.message?.let { Text(it) }

            if (state.chats.isEmpty()) {
                SectionCard {
                    EmptyHint(
                        Icons.Filled.Forum,
                        tr("Sin mensajes todavía. Aparecen cuando WhatsApp muestra una notificación."),
                    )
                    OutlinedButton(onClick = whatsApp::refresh) { Text(tr("Actualizar")) }
                }
                return@Column
            }

            Button(
                onClick = whatsApp::summarize,
                enabled = !state.summarizing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.summarizing) tr("Revisando…") else tr("Resumir mensajes")) }
            if (state.summarizing) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.summary?.let { summary ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        summary,
                        modifier = Modifier.padding(Spacing.lg),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            state.chats.forEach { chat ->
                key(chat.id) {
                    val draft = state.drafts[chat.id].orEmpty()
                    val drafting = state.drafting == chat.id
                    SectionCard(title = chat.title) {
                        if (chat.messages.isNotEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(
                                    Modifier.padding(Spacing.md),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                                ) {
                                    chat.messages.takeLast(VISIBLE_MESSAGES).forEach { message ->
                                        Text(
                                            "${message.sender ?: tr("Tú")}: ${message.text}",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { whatsApp.setDraft(chat.id, it) },
                            label = { Text(tr("Respuesta o idea")) },
                            enabled = !drafting,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (drafting) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (!chat.canReply) {
                            MutedText(tr("Sin respuesta rápida: responde en WhatsApp."))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { whatsApp.draft(chat.id) },
                                enabled = state.drafting == null,
                            ) { Text(tr("Redactar con Claude")) }
                            Button(
                                onClick = { confirming = chat to draft.trim() },
                                enabled = chat.canReply && !drafting && draft.isNotBlank(),
                            ) { Text(tr("Enviar…")) }
                        }
                    }
                }
            }
            TextButton(onClick = whatsApp::clear) { Text(tr("Borrar la lista")) }
        }
    }

    confirming?.let { (chat, text) ->
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(tr("¿Enviar a {0}?", chat.title)) },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = null
                    whatsApp.send(chat.id, text)
                }) { Text(tr("Enviar")) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(tr("Cancelar")) } },
        )
    }
}

/** Estado vacío: icono discreto y una frase que explica qué falta. */
@Composable
private fun EmptyHint(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        MutedText(text, Modifier.weight(1f))
    }
}

private fun appInfo(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

private fun open(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
}

/** «Mensajes guardados»: cuántos hay, desde cuándo, cuánto duran y cómo borrarlos. Componentes planos. */
@Composable
private fun SavedMessagesSection(whatsApp: WhatsAppController, count: Int, since: Long?, localAi: Boolean) {
    var confirmingClear by remember { mutableStateOf(false) }
    // El almacén se abre fuera del hilo principal.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { whatsApp.refreshSaved() } }
    SectionCard(title = tr("Mensajes guardados")) {
        Text(
            if (count == 0 || since == null) tr("Todavía no hay mensajes guardados.")
            else tr("{0} mensajes guardados, desde el {1}.", count, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(since))),
            style = MaterialTheme.typography.bodyLarge,
        )
        MutedText(
            tr(
                "Se guardan solo en este teléfono, cifrados. Se borran solos a los 7 días o al pasar de 500. " +
                    "No se suben a internet ni entran en las copias de seguridad. No puedo leer los chats viejos.",
            ),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                tr("Dejar que la IA del teléfono lea mis mensajes guardados"),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = localAi, onCheckedChange = whatsApp::setLocalAi)
        }
        MutedText(tr("Solo la IA que corre dentro del teléfono (Qwen). Nunca una IA de internet."))
        OutlinedButton(
            onClick = { confirmingClear = true },
            enabled = count > 0,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Borrar mensajes guardados")) }
    }
    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text(tr("¿Borrar los mensajes guardados?")) },
            text = { Text(tr("Se borran de este teléfono y no se pueden recuperar.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingClear = false
                    whatsApp.clearSaved()
                }) { Text(tr("Borrar")) }
            },
            dismissButton = { TextButton(onClick = { confirmingClear = false }) { Text(tr("Cancelar")) } },
        )
    }
}
