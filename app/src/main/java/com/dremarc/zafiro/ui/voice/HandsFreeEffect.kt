package com.dremarc.zafiro.ui.voice

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.voice.VoiceController
import com.dremarc.zafiro.voice.VoiceStatus
import com.dremarc.zafiro.wake.HandsFree
import com.dremarc.zafiro.wake.HandsFreeStep
import com.dremarc.zafiro.wake.WakeWord
import kotlinx.coroutines.delay

/**
 * Panel abierto al decir «Zafiro»: por defecto atiende una orden y se cierra, y Zafiro vuelve a
 * esperar «Zafiro». Con «Seguir conversando» encendido, tras cada respuesta vuelve a escuchar. Si
 * pasan 5 segundos sin que le hables se cierra (ahorra batería y consultas a la IA).
 */
@Composable
internal fun HandsFreeEffect(controller: VoiceController, close: () -> Unit) {
    val context = LocalContext.current
    val keepGoing = remember { WakeWord.keepConversation(context) }
    val ui by controller.state.collectAsStateWithLifecycle()
    var started by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf(false) }
    LaunchedEffect(ui.status, ui.transcript, ui.error, ui.pending) {
        if (ui.status == VoiceStatus.Listening) started = true
        if (ui.transcript.isNotBlank() || ui.status == VoiceStatus.Thinking || ui.status == VoiceStatus.Speaking) heard = true
        if (!started) return@LaunchedEffect
        val since = SystemClock.elapsedRealtime()
        while (true) {
            val step = HandsFree.step(
                status = ui.status,
                transcript = ui.transcript,
                hasError = ui.error != null,
                pending = ui.pending != null,
                quietForMs = SystemClock.elapsedRealtime() - since,
                keepGoing = keepGoing,
            )
            when (step) {
                HandsFreeStep.CLOSE -> {
                    WakeWord.sessionEnded(heard)
                    close()
                    return@LaunchedEffect
                }
                HandsFreeStep.LISTEN_AGAIN -> {
                    controller.startListening()
                    return@LaunchedEffect
                }
                HandsFreeStep.WAIT -> delay(250)
            }
        }
    }
}
