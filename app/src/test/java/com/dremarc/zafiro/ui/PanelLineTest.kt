package com.dremarc.zafiro.ui

import com.dremarc.zafiro.ui.voice.PanelLine
import com.dremarc.zafiro.ui.voice.PanelLineKind
import com.dremarc.zafiro.ui.voice.panelLine
import com.dremarc.zafiro.voice.PendingConfirmation
import com.dremarc.zafiro.voice.VoiceCommand
import com.dremarc.zafiro.voice.VoiceStatus
import com.dremarc.zafiro.voice.VoiceUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelLineTest {
    @Test fun errorWins() =
        assertEquals(PanelLine(PanelLineKind.Error, "x"), panelLine(VoiceUiState(error = "x", reply = "r"), null))

    @Test fun micDeniedShowsAsError() =
        assertEquals(PanelLine(PanelLineKind.Error, "sin mic"), panelLine(VoiceUiState(), "sin mic"))

    @Test fun pendingPrompt() {
        val pending = PendingConfirmation(VoiceCommand.ListApps, "¿Llamo a Ana?")
        assertEquals(PanelLine(PanelLineKind.Prompt, "¿Llamo a Ana?"), panelLine(VoiceUiState(pending = pending, reply = "otro"), null))
    }

    @Test fun listeningShowsLiveTranscript() =
        assertEquals(PanelLine(PanelLineKind.Transcript, "abre cla"), panelLine(VoiceUiState(status = VoiceStatus.Listening, transcript = "abre cla", reply = "vieja"), null))

    @Test fun thinkingShowsHeardNotOldReply() =
        assertEquals(PanelLine(PanelLineKind.Transcript, "abre claude"), panelLine(VoiceUiState(status = VoiceStatus.Thinking, transcript = "abre claude", reply = "vieja"), null))

    @Test fun speakingShowsReply() =
        assertEquals(PanelLine(PanelLineKind.Reply, "Abriendo claude.ai."), panelLine(VoiceUiState(status = VoiceStatus.Speaking, transcript = "abre claude", reply = "Abriendo claude.ai."), null))

    @Test fun speakingInSyncShowsOnlyWhatWasSaid() {
        val state = VoiceUiState(status = VoiceStatus.Speaking, transcript = "qué tal", reply = "Bien, gracias. ¿Y tú?", shown = 5)
        assertEquals(PanelLine(PanelLineKind.Reply, "Bien,"), panelLine(state, null))
        assertEquals(PanelLine(PanelLineKind.Transcript, "qué tal"), panelLine(state.copy(shown = 0), null))
        assertEquals(PanelLine(PanelLineKind.Reply, "Bien, gracias. ¿Y tú?"), panelLine(state.copy(status = VoiceStatus.Idle), null))
    }

    @Test fun pendingPromptIsNeverHiddenBySync() {
        val pending = PendingConfirmation(VoiceCommand.ListApps, "¿Envío a Ana: «hola»?")
        assertEquals(PanelLineKind.Prompt, panelLine(VoiceUiState(status = VoiceStatus.Speaking, pending = pending, shown = 0), null).kind)
    }

    @Test fun emptyIsHint() = assertEquals(PanelLine(PanelLineKind.Hint, ""), panelLine(VoiceUiState(), null))
}
