package com.dremarc.zafiro.voice

import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Role

/**
 * Contexto corto de la sesión de voz para entender «¿y cuántos habitantes tiene?». Solo vive en
 * memoria, caduca tras unos minutos sin hablar y no guarda llamadas, mensajes, notificaciones ni
 * recordatorios. Es texto para la IA: por sí solo no ejecuta nada.
 */
class VoiceMemory(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private data class Turn(val request: String, val result: String)

    private val turns = ArrayDeque<Turn>()
    private var last = 0L

    fun remember(request: String, command: VoiceCommand, result: String) {
        if (!safe(command) || MESSAGING.containsMatchIn(fold(request))) return
        expire()
        turns.addLast(Turn(NUMBER.replace(request, "…").take(MAX_CHARS), result.take(MAX_CHARS)))
        while (turns.size > MAX_TURNS) turns.removeFirst()
        last = clock()
    }

    fun history(): List<ChatMessage> {
        expire()
        return turns.flatMap {
            listOf(message(Role.USER, it.request), message(Role.ASSISTANT, it.result))
        }
    }

    fun clear() = turns.clear()

    private fun expire() {
        if (clock() - last >= IDLE_MS) turns.clear()
    }

    private fun message(role: Role, text: String) = ChatMessage(0, "voice", role, text, 0)

    // Lista cerrada: una orden nueva no entra en el historial hasta que se decida aquí.
    private fun safe(command: VoiceCommand): Boolean = when (command) {
        is VoiceCommand.Reply, is VoiceCommand.OpenApp, is VoiceCommand.OpenUrl, is VoiceCommand.WebSearch,
        is VoiceCommand.PlayMusic, is VoiceCommand.PlayVideo, is VoiceCommand.MediaControl, is VoiceCommand.Navigate,
        is VoiceCommand.SetAlarm, is VoiceCommand.SetTimer,
        -> true
        // Las macros de mods pueden leer notificaciones: solo se guarda el plan de la IA.
        is VoiceCommand.ModMacro -> command.modId == AiActionParser.AI_PLAN && command.steps.all(::safe)
        else -> false
    }

    internal companion object {
        const val MAX_TURNS = 4
        const val MAX_CHARS = 300
        const val IDLE_MS = 5 * 60_000L
        val MESSAGING = Regex("""\b(mensaje|message|whatsapp|wasap|sms|dile|escribele|envia\w*|manda\w*)\b""")
        val NUMBER = Regex("""\+?\d(?:[ \-.()]*\d){5,}""")
    }
}
