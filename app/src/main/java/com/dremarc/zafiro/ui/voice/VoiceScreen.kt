package com.dremarc.zafiro.ui.voice

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.GlassCard
import com.dremarc.zafiro.ui.common.GlowButton
import com.dremarc.zafiro.ui.common.SectionHeader
import com.dremarc.zafiro.ui.theme.Glow
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.voice.VoiceController
import com.dremarc.zafiro.voice.VoiceStatus

private const val PREFS = "voice"
private const val KEY_CONTACTS_ASKED = "contacts_asked"

/** Pantalla del asistente de voz: orbe, transcripción en vivo, confirmación e historial. */
@Composable
fun VoiceScreen(controller: VoiceController, onBack: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var showContactsRationale by rememberSaveable { mutableStateOf(false) }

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
    DisposableEffect(controller) { onDispose { controller.stopListening() } }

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

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().padding(horizontal = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"))
            }
            Text(tr("Asistente de voz"), style = MaterialTheme.typography.titleLarge)
        }

        Box(Modifier.padding(vertical = Spacing.xl), contentAlignment = Alignment.Center) {
            VoiceOrb(
                status = state.status,
                amplitude = state.amplitude,
                onClick = { if (state.status == VoiceStatus.Listening) controller.stopListening() else begin() },
            )
        }

        Text(
            text = statusText(state.status),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val shown = state.transcript.ifBlank { if (state.status == VoiceStatus.Idle) tr("Toca el orbe y habla") else "" }
        Text(
            text = shown,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
        )
        val message = state.error ?: if (micDenied) tr("Permiso de micrófono denegado") else null
        if (message != null) {
            Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        } else if (state.reply.isNotBlank() && state.pending == null) {
            Text(state.reply, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        state.pending?.let { pending ->
            GlassCard(Modifier.padding(vertical = Spacing.md)) {
                Text(tr("Confirma antes de continuar"), style = MaterialTheme.typography.labelLarge)
                Text(pending.prompt, style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    GlowButton(tr("Confirmar"), onClick = controller::confirm, modifier = Modifier.weight(1f))
                    TextButton(onClick = controller::cancel, modifier = Modifier.weight(1f)) { Text(tr("Cancelar")) }
                }
            }
        }

        if (state.history.isNotEmpty()) {
            SectionHeader(tr("Historial"), Modifier.fillMaxWidth())
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(state.history) { entry ->
                    GlassCard(contentPadding = Spacing.md) {
                        Text(entry.heard, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            entry.outcome,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (entry.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun statusText(status: VoiceStatus): String = when (status) {
    VoiceStatus.Idle -> tr("Listo")
    VoiceStatus.Listening -> tr("Escuchando…")
    VoiceStatus.Thinking -> tr("Pensando…")
    VoiceStatus.Speaking -> tr("Hablando…")
    VoiceStatus.Error -> tr("Error")
}

/** Orbe dorado: crece con la voz al escuchar y late despacio mientras piensa. */
@Composable
private fun VoiceOrb(status: VoiceStatus, amplitude: Float, onClick: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val level by animateFloatAsState(
        targetValue = if (status == VoiceStatus.Listening) amplitude else 0f,
        animationSpec = tween(if (reduce) 0 else 120),
        label = "orb-level",
    )
    val pulse = rememberInfiniteTransition(label = "orb-pulse")
    val beat by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "orb-beat",
    )
    val busy = !reduce && (status == VoiceStatus.Thinking || status == VoiceStatus.Speaking)
    val core = if (status == VoiceStatus.Error) MaterialTheme.colorScheme.error else Glow.gold
    val description = tr("Asistente de voz")
    Box(
        Modifier.size(220.dp).clip(CircleShape).semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val scale = 0.55f + level * 0.35f + if (busy) beat * 0.1f else 0f
            val radius = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(core.copy(alpha = Glow.strong), core.copy(alpha = Glow.soft), Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = radius,
                ),
                radius = radius * (0.7f + level * 0.3f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(core.copy(alpha = 0.95f), core.copy(alpha = 0.55f)),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = radius * scale,
                ),
                radius = radius * scale * 0.8f,
            )
        }
        Icon(
            imageVector = if (status == VoiceStatus.Listening) Icons.Filled.Stop else Icons.Filled.Mic,
            contentDescription = null,
            tint = Color(0xFF1A0E00),
            modifier = Modifier.size(40.dp),
        )
    }
}
