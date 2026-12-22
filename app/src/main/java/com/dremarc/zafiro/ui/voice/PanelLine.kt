package com.dremarc.zafiro.ui.voice

import com.dremarc.zafiro.voice.SpeechReveal
import com.dremarc.zafiro.voice.VoiceStatus
import com.dremarc.zafiro.voice.VoiceUiState

enum class PanelLineKind { Error, Prompt, Transcript, Reply, Hint }

data class PanelLine(val kind: PanelLineKind, val text: String)

fun panelLine(state: VoiceUiState, micDeniedText: String?): PanelLine {
    val error = state.error ?: micDeniedText
    if (error != null) return PanelLine(PanelLineKind.Error, error)
    state.pending?.let { return PanelLine(PanelLineKind.Prompt, it.prompt) }
    val settled = state.status == VoiceStatus.Idle || state.status == VoiceStatus.Speaking
    // Al ritmo de la voz: mientras no suena nada, sigue a la vista lo que dijiste.
    val reply = SpeechReveal.visible(state.reply, state.shown, state.status == VoiceStatus.Speaking)
    return when {
        settled && reply.isNotBlank() -> PanelLine(PanelLineKind.Reply, reply)
        state.transcript.isNotBlank() -> PanelLine(PanelLineKind.Transcript, state.transcript)
        else -> PanelLine(PanelLineKind.Hint, "")
    }
}
