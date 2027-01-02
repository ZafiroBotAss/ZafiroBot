package com.dremarc.zafiro.ui.voice

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.height
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.common.pencilUnderline
import com.dremarc.zafiro.ui.common.paperSheet
import com.dremarc.zafiro.ui.common.PencilWave
import com.dremarc.zafiro.ui.common.TornPaperShape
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.anim.AssistantOrb
import com.dremarc.zafiro.ui.common.GlowButton
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.voice.VoiceCommand
import com.dremarc.zafiro.voice.VoiceController
import com.dremarc.zafiro.ui.welcome.GuideHintCard
import com.dremarc.zafiro.ui.welcome.MicRationaleSheet
import com.dremarc.zafiro.voice.VoiceStatus

private const val PREFS = "voice"
private const val KEY_CONTACTS_ASKED = "contacts_asked"
private const val HEIGHT_FRACTION = 0.3f
private const val MIN_HEIGHT_DP = 190
private const val MAX_HEIGHT_DP = 320
private const val TEXT_HEIGHT_FRACTION = 0.4f

/**
 * Los contactos se piden solo cuando hace falta: una llamada o un mensaje que quedó sin número
 * porque no hay permiso. Nunca antes del micrófono ni al abrir el panel.
 */
internal fun needsContactsPermission(command: VoiceCommand?, hasPermission: Boolean): Boolean = !hasPermission && when (command) {
    is VoiceCommand.Call -> command.number == null
    is VoiceCommand.SendMessage -> command.number == null
    else -> false
}

/**
 * [hint]: frase que la guía de inicio pide probar (ya traducida); se muestra con «Prueba a decir:».
 * [typed]: hay una orden escrita en la cola del controlador (chat): se ejecuta sin pedir ni abrir el micrófono.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicePanel(
    controller: VoiceController,
    onDismiss: () -> Unit,
    handsFree: Boolean = false,
    resume: Boolean = false,
    hint: String? = null,
    typed: Boolean = false,
) {
    val ui = controller.state.collectAsStateWithLifecycle()
    val status by remember { derivedStateOf { ui.value.status } }
    val amplitude = remember { derivedStateOf { ui.value.amplitude } }
    val pending by remember { derivedStateOf { ui.value.pending != null } }
    val context = LocalContext.current
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var showContactsRationale by rememberSaveable { mutableStateOf(false) }
    val micDeniedText = if (micDenied) tr("Permiso de micrófono denegado") else null
    val line by remember(micDeniedText) { derivedStateOf { panelLine(ui.value, micDeniedText) } }

    var showMicSheet by rememberSaveable { mutableStateOf(false) }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) controller.startListening() else micDenied = true
    }
    fun begin() {
        if (controller.hasAudioPermission()) controller.startListening() else showMicSheet = true
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // La orden que esperaba quedó sin número: se descarta y se vuelve a escuchar para que la repitas.
        if (granted) {
            controller.cancel()
            begin()
        }
    }

    LaunchedEffect(Unit) {
        if (resume) return@LaunchedEffect
        // Orden escrita en el chat: se ejecuta sin micrófono (y sin pedirlo).
        // Tras girar la pantalla la orden escrita ya se ejecutó: sin nada en cola no se abre el micrófono.
        if (typed) {
            if (controller.hasQueuedTyped()) controller.startListening()
        } else {
            begin()
        }
    }

    // Contactos: solo al primer intento de llamar o mandar un mensaje sin poder buscar el contacto.
    val pendingCommand by remember { derivedStateOf { ui.value.pending?.command } }
    LaunchedEffect(pendingCommand) {
        if (!needsContactsPermission(pendingCommand, controller.hasContactsPermission())) return@LaunchedEffect
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_CONTACTS_ASKED, false)) {
            prefs.edit().putBoolean(KEY_CONTACTS_ASKED, true).apply()
            showContactsRationale = true
        }
    }
    DisposableEffect(controller) { onDispose { controller.closeSession() } }

    if (showContactsRationale) {
        AlertDialog(
            onDismissRequest = { showContactsRationale = false },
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
                TextButton(onClick = { showContactsRationale = false }) { Text(tr("Ahora no")) }
            },
        )
    }

    if (showMicSheet) {
        MicRationaleSheet(
            onUnderstood = {
                showMicSheet = false
                audioPermission.launch(Manifest.permission.RECORD_AUDIO)
            },
            // «Ahora no»: no se pide nada y el paso de la guía queda sin marcar.
            onLater = { showMicSheet = false },
        )
    }

    val screenHeight = LocalConfiguration.current.screenHeightDp
    val minHeight = (screenHeight * HEIGHT_FRACTION).toInt().coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP).dp

    // Cerrar a propósito corta todo; si el panel se va al abrirse otra app, lo pendiente se dice.
    val close = {
        controller.stopListening()
        onDismiss()
    }
    if (handsFree) HandsFreeEffect(controller, close)

    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // Una hoja arrancada del cuaderno: borde roto arriba y cuadrícula, negra o blanca según Ajustes.
        shape = remember { TornPaperShape() },
        containerColor = Arena.background,
        contentColor = Arena.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.16f),
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .paperSheet()
                .padding(horizontal = Spacing.lg)
                .padding(top = Spacing.lg, bottom = Spacing.md),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Text(
                        statusText(status),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Arena.textPrimary,
                        modifier = Modifier.pencilUnderline(Arena.textPrimary, overhang = 4.dp),
                    )
                }
                IconButton(onClick = close) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Cerrar"))
                }
            }
            // Sin internet: una etiqueta pequeña; todo lo que se puede hacer en el teléfono sigue funcionando.
            val online by remember { com.dremarc.zafiro.data.net.OnlineState.get(context).online }.collectAsStateWithLifecycle()
            if (!online) com.dremarc.zafiro.ui.voice.OfflineBadge()
            if (hint != null) GuideHintCard(phrase = hint, modifier = Modifier.padding(top = Spacing.xs))
            Row(
                Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                MiniOrb(
                    status = { status },
                    amplitude = amplitude,
                    onClick = {
                        when (status) {
                            VoiceStatus.Listening -> controller.stopListening()
                            // Pensando: tocar cancela la petición. Antes abría el micrófono con la respuesta en camino.
                            VoiceStatus.Thinking -> controller.stopListening()
                            VoiceStatus.Speaking -> controller.interrupt()
                            else -> begin()
                        }
                    },
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    PanelText(line = { line }, status = { status }, modifier = Modifier.weight(1f, fill = false))
                    if (status == VoiceStatus.Listening) {
                        PencilWave({ amplitude.value }, Modifier.fillMaxWidth().height(40.dp).clearAndSetSemantics { })
                    }
                }
            }
            // Botón Callar: corta la voz y vuelve a escucharte.
            if (status == VoiceStatus.Speaking && !pending) {
                GlowButton(
                    tr("Callar"),
                    onClick = controller::interrupt,
                    icon = ZIcons.Stop,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                )
            }
            if (pending) {
                Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    GlowButton(tr("Confirmar"), onClick = controller::confirm, modifier = Modifier.weight(1f))
                    TextButton(onClick = controller::cancel, modifier = Modifier.weight(1f)) { Text(tr("Cancelar")) }
                }
            }
        }
    }
}

@Composable
private fun PanelText(line: () -> PanelLine, status: () -> VoiceStatus, modifier: Modifier = Modifier) {
    val current = line()
    val hint = tr("Toca los peces y habla")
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
            // La respuesta que ya se está leyendo en voz alta no se anuncia palabra a palabra.
            .semantics { if (!(current.kind == PanelLineKind.Reply && status() == VoiceStatus.Speaking)) liveRegion = LiveRegionMode.Polite },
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
    // Lo que hará el toque, para TalkBack. Reposo y error no llevan etiqueta: abren el micrófono.
    val action = when (current) {
        VoiceStatus.Listening -> tr("Parar")
        VoiceStatus.Thinking -> tr("Cancelar")
        VoiceStatus.Speaking -> tr("Callar")
        else -> null
    }
    Box(
        Modifier.size(120.dp).clip(CircleShape).semantics { contentDescription = description }
            .clickable(onClickLabel = action, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AssistantOrb(status = current, amplitude = { amplitude.value }, modifier = Modifier.fillMaxSize())
    }
}
