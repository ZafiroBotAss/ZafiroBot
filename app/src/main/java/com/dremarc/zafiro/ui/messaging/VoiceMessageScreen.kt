package com.dremarc.zafiro.ui.messaging

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.voice.MicPermission
import com.dremarc.zafiro.data.voice.SpeechInput
import com.dremarc.zafiro.domain.messaging.MessageState
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.anim.ActionMode
import com.dremarc.zafiro.ui.anim.ActionButton
import com.dremarc.zafiro.ui.anim.actionModeFor
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.ScreenColumn
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.Spacing

@Composable
fun VoiceMessageScreen(
    viewModel: VoiceMessageViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val text by viewModel.text.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reduce = LocalReduceMotion.current
    val snackbarHostState = remember { SnackbarHostState() }
    val speech = remember { SpeechInput(context.applicationContext) }

    DisposableEffect(Unit) {
        onDispose {
            speech.release()
            viewModel.onListeningStopped()
        }
    }

    val pending = state as? MessageState.PendingUndo
    val undoLabel = tr("Deshacer")
    LaunchedEffect(pending) {
        if (pending == null) return@LaunchedEffect
        val target = pending.message.recipientName ?: tr("el destinatario por defecto")
        val result = snackbarHostState.showSnackbar(
            message = tr("Enviando a {0}…", target),
            actionLabel = undoLabel,
            duration = SnackbarDuration.Indefinite,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undo()
    }

    fun startListening() {
        viewModel.onListeningStarted()
        speech.start(
            onPartialText = viewModel::onPartialSpeech,
            onFinalText = viewModel::onFinalSpeech,
            onFailure = viewModel::onSpeechFailure,
            onFinished = viewModel::onListeningStopped,
        )
    }

    val requestMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else {
            viewModel.onSpeechFailure(tr("Permiso de micrófono denegado"))
            MicPermission.onDenied(context)
        }
    }

    fun onMicClick() {
        if (state is MessageState.Listening) {
            speech.stop()
            return
        }
        if (!speech.isAvailable()) {
            viewModel.onSpeechFailure(tr("Reconocimiento de voz no disponible en este dispositivo"))
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else requestMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    val busy = state is MessageState.PendingUndo || state is MessageState.Sending
    val mode = actionModeFor(isStreaming = false, canSend = text.isNotBlank() && state !is MessageState.Listening)

    ScreenColumn(
        title = tr("Mensajes por voz"),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) {
        MutedText(tr("Escribe o dicta un mensaje. Di 'dile a Ana que llego tarde' para elegir contacto; si no, va al chat por defecto. Se envía solo, con 3 segundos para deshacer."))

        SectionCard(title = tr("Mensaje")) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = viewModel::onTextChange,
                    label = { Text(tr("Mensaje")) },
                    enabled = !busy,
                    minLines = 3,
                    maxLines = 8,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (!busy) viewModel.submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    StatusLine(state, reduce, Modifier.weight(1f))
                    ActionButton(
                        mode = mode,
                        listening = state is MessageState.Listening,
                        enabled = !busy,
                        onClick = { if (mode == ActionMode.Send) viewModel.submit() else onMicClick() },
                        contentDescription = if (mode == ActionMode.Send) tr("Enviar") else tr("Dictar mensaje"),
                    )
                }
                if (state is MessageState.Sending) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }

        TextButton(onClick = onOpenSettings) {
            Text(tr("Configurar Telegram"))
        }
    }
}

@Composable
private fun StatusLine(state: MessageState, reduce: Boolean, modifier: Modifier) {
    val label = when (state) {
        MessageState.Idle -> tr("Listo")
        MessageState.Listening -> tr("Escuchando…")
        is MessageState.PendingUndo -> tr("Se enviará en unos segundos")
        is MessageState.Sending -> tr("Enviando…")
        MessageState.Sent -> tr("Mensaje enviado")
        is MessageState.Error -> state.message
    }
    val color by animateColorAsState(
        targetValue = when (state) {
            is MessageState.Error -> MaterialTheme.colorScheme.error
            MessageState.Sent, MessageState.Listening -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (reduce) snap() else tween(250),
        label = "messageStatusColor",
    )
    AnimatedContent(
        targetState = label,
        transitionSpec = {
            if (reduce) ContentTransform(EnterTransition.None, ExitTransition.None)
            else fadeIn(tween(180)) togetherWith fadeOut(tween(120))
        },
        modifier = modifier,
        label = "messageStatus",
    ) { value ->
        Text(value, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}
