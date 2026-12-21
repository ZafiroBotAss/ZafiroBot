package com.dremarc.zafiro.ui.voice

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.anim.AssistantOrb
import com.dremarc.zafiro.ui.common.GlowButton
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.OnSapphire
import com.dremarc.zafiro.ui.theme.Radius
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.voice.VoiceController
import com.dremarc.zafiro.voice.VoiceStatus

private const val PREFS = "voice"
private const val KEY_CONTACTS_ASKED = "contacts_asked"
private const val HEIGHT_FRACTION = 0.3f
private const val MIN_HEIGHT_DP = 190
private const val MAX_HEIGHT_DP = 320
private const val TEXT_HEIGHT_FRACTION = 0.4f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicePanel(controller: VoiceController, onDismiss: () -> Unit) {
    val ui = controller.state.collectAsStateWithLifecycle()
    val status by remember { derivedStateOf { ui.value.status } }
    val amplitude = remember { derivedStateOf { ui.value.amplitude } }
    val pending by remember { derivedStateOf { ui.value.pending != null } }
    val context = LocalContext.current
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var showContactsRationale by rememberSaveable { mutableStateOf(false) }
    val micDeniedText = if (micDenied) tr("Permiso de micrófono denegado") else null
    val line by remember(micDeniedText) { derivedStateOf { panelLine(ui.value, micDeniedText) } }

    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) controller.startListening() else micDenied = true
    }
    fun begin() {
        if (controller.hasAudioPermission()) controller.startListening() else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { begin() }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!controller.hasContactsPermission() && !prefs.getBoolean(KEY_CONTACTS_ASKED, false)) {
            prefs.edit().putBoolean(KEY_CONTACTS_ASKED, true).apply()
            showContactsRationale = true
        } else {
            begin()
        }
    }
    DisposableEffect(controller) { onDispose { controller.closeSession() } }

    if (showContactsRationale) {
        AlertDialog(
            onDismissRequest = { showContactsRationale = false; begin() },
            title = { Text(tr("Contactos para tus órdenes")) },
            text = {
                Text(
                    tr("Para entender \"llama a Ana\" o \"mándale un mensaje a Ana\", Zafiro busca el nombre en tus contactos. Solo se lee en tu teléfono para encontrar el número. Antes de llamar o enviar nada siempre te pide confirmación."),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showContactsRationale = false
                    contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                }) { Text(tr("Permitir")) }
            },
            dismissButton = {
                TextButton(onClick = { showContactsRationale = false; begin() }) { Text(tr("Ahora no")) }
            },
        )
    }

    val screenHeight = LocalConfiguration.current.screenHeightDp
    val minHeight = (screenHeight * HEIGHT_FRACTION).toInt().coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP).dp
    val colors = MaterialTheme.colorScheme

    // Cerrar a propósito corta todo; si el panel se va al abrirse otra app, lo pendiente se dice.
    val close = {
        controller.stopListening()
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = Radius.sheet + 8.dp, topEnd = Radius.sheet + 8.dp),
        containerColor = colors.surfaceContainerLow.copy(alpha = 0.94f),
        scrimColor = Color.Black.copy(alpha = 0.16f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = 0.10f), Color.Transparent)))
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.md)
                .imePadding(),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    statusText(status),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = close) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Cerrar"))
                }
            }
            Row(
                Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                MiniOrb(status = { status }, amplitude = amplitude, onClick = { if (status == VoiceStatus.Listening) controller.stopListening() else begin() })
                PanelText(line = { line }, status = { status }, modifier = Modifier.weight(1f))
            }
            if (pending) {
                Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    GlowButton(tr("Confirmar"), onClick = controller::confirm, modifier = Modifier.weight(1f))
                    TextButton(onClick = controller::cancel, modifier = Modifier.weight(1f)) { Text(tr("Cancelar")) }
                }
            }
            // PRUEBA: quitar antes de publicar.
            TestInput(onSend = controller::submitText)
        }
    }
}

/** PRUEBA: escribir una orden en vez de decirla. */
@Composable
private fun TestInput(onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun send() {
        if (text.isBlank()) return
        onSend(text)
        text = ""
    }
    Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(tr("Escribe una orden de prueba")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = ::send) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = tr("Enviar"))
        }
    }
}

@Composable
private fun PanelText(line: () -> PanelLine, status: () -> VoiceStatus, modifier: Modifier = Modifier) {
    val current = line()
    val hint = tr("Toca el orbe y habla")
    val text = if (current.kind == PanelLineKind.Hint) {
        when (status()) {
            VoiceStatus.Idle -> hint
            else -> ""
        }
    } else current.text
    val color = when (current.kind) {
        PanelLineKind.Error -> MaterialTheme.colorScheme.error
        PanelLineKind.Reply, PanelLineKind.Hint -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    // Lo dictado se resume; respuestas, confirmaciones y errores se leen enteros desplazando.
    val whole = current.kind != PanelLineKind.Transcript && current.kind != PanelLineKind.Hint
    val maxHeight = (LocalConfiguration.current.screenHeightDp * TEXT_HEIGHT_FRACTION).dp
    val scroll = remember(current.text) { ScrollState(0) }
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = color,
        maxLines = if (whole) Int.MAX_VALUE else 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .heightIn(max = maxHeight)
            .verticalScroll(scroll)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun statusText(status: VoiceStatus): String = when (status) {
    VoiceStatus.Idle -> tr("Listo")
    VoiceStatus.Listening -> tr("Escuchando…")
    VoiceStatus.Thinking -> tr("Pensando…")
    VoiceStatus.Speaking -> tr("Hablando…")
    VoiceStatus.Error -> tr("Error")
}

@Composable
private fun MiniOrb(status: () -> VoiceStatus, amplitude: State<Float>, onClick: () -> Unit) {
    val current = status()
    val description = tr("Asistente de voz")
    Box(
        Modifier.size(76.dp).clip(CircleShape).semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AssistantOrb(status = current, amplitude = { amplitude.value }, modifier = Modifier.fillMaxSize())
        Icon(
            imageVector = if (current == VoiceStatus.Listening) ZIcons.Stop else ZIcons.Mic,
            contentDescription = null,
            tint = OnSapphire,
            modifier = Modifier.size(24.dp),
        )
    }
}
