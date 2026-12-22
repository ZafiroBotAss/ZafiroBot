package com.dremarc.zafiro.wake

import com.dremarc.zafiro.voice.VoiceStatus

enum class WakeRoute { ORB, ASSISTANT_PANEL, DIRECT_PANEL, NOTIFICATION }

object WakeRouting {
    fun route(canDrawOverlays: Boolean, orbEnabled: Boolean, assistantReady: Boolean): WakeRoute = when {
        canDrawOverlays && orbEnabled -> WakeRoute.ORB
        assistantReady -> WakeRoute.ASSISTANT_PANEL
        canDrawOverlays -> WakeRoute.DIRECT_PANEL
        else -> WakeRoute.NOTIFICATION
    }
}

object OrbCaption {
    const val MAX_CHARS = 60

    fun truncate(text: String, max: Int = MAX_CHARS): String {
        val line = text.replace(Regex("\\s+"), " ").trim()
        if (line.length <= max) return line
        return line.take(max - 1).trimEnd() + "…"
    }

    fun of(status: VoiceStatus, transcript: String, reply: String, error: String?, max: Int = MAX_CHARS): String = when {
        error != null -> truncate(error, max)
        status == VoiceStatus.Listening -> truncate(transcript, max)
        status == VoiceStatus.Thinking -> truncate(transcript, max)
        else -> truncate(reply.ifBlank { transcript }, max)
    }
}

enum class OrbStep { WAIT, LISTEN_AGAIN, CLOSE, HAND_OVER }

object OrbSession {
    /**
     * [started]: ya empezó a escuchar al menos una vez. Antes de eso, un Idle es el arranque y no
     * el final de la respuesta, así que se espera (con tope de [WakeSpec.SILENCE_CLOSE_MS]).
     * [keepGoing]: «Seguir conversando sin decir Zafiro»; apagado, tras la respuesta se cierra.
     */
    fun step(
        status: VoiceStatus,
        transcript: String,
        hasError: Boolean,
        pending: Boolean,
        quietForMs: Long,
        started: Boolean = true,
        keepGoing: Boolean = false,
    ): OrbStep {
        if (pending) return OrbStep.HAND_OVER
        if (!started && status == VoiceStatus.Idle && !hasError) {
            return if (quietForMs >= WakeSpec.SILENCE_CLOSE_MS) OrbStep.CLOSE else OrbStep.WAIT
        }
        return when (HandsFree.step(status, transcript, hasError, false, quietForMs, keepGoing = keepGoing)) {
            HandsFreeStep.WAIT -> OrbStep.WAIT
            HandsFreeStep.LISTEN_AGAIN -> OrbStep.LISTEN_AGAIN
            HandsFreeStep.CLOSE -> OrbStep.CLOSE
        }
    }
}
