package com.dremarc.zafiro.ui.voice

import com.dremarc.zafiro.voice.VoiceStatus
import com.dremarc.zafiro.voice.VoiceUiState

enum class PanelLineKind { Error, Prompt, Transcript, Reply, Hint }

data class PanelLine(val kind: PanelLineKind, val text: String)

fun panelLine(state: VoiceUiState, micDeniedText: String?): PanelLine {
    val error = state.error ?: micDeniedText
    if (error != null) return PanelLine(PanelLineKind.Error, error)
    state.pending?.let { return PanelLine(PanelLineKind.Prompt, it.prompt) }
    val settled = state.status == VoiceStatus.Idle || state.status == VoiceStatus.Speaking
    return when {
        settled && state.reply.isNotBlank() -> PanelLine(PanelLineKind.Reply, state.reply)
        state.transcript.isNotBlank() -> PanelLine(PanelLineKind.Transcript, state.transcript)
        else -> PanelLine(PanelLineKind.Hint, "")
    }
}
