package com.dremarc.zafiro.voice

import com.dremarc.zafiro.i18n.tr

object ModMacroRunner {
    const val MAX_STEPS = 10

    suspend fun run(
        steps: List<VoiceCommand>,
        gate: ConfirmationGate,
        prepare: suspend (VoiceCommand) -> VoiceCommand,
        confirm: suspend (VoiceCommand) -> Boolean,
        execute: suspend (GateOutcome.Execute) -> ActionResult,
        /** Si se corta a medias, las respuestas que faltaban se dicen igualmente. */
        keepReplies: Boolean = false,
    ): ActionResult {
        if (steps.isEmpty()) return ActionResult(false, tr("No he entendido la orden."))
        val messages = mutableListOf<String>()
        val planned = steps.take(MAX_STEPS)
        fun stop(ok: Boolean, index: Int): ActionResult {
            if (keepReplies) messages += planned.drop(index + 1).filterIsInstance<VoiceCommand.Reply>().map { it.text }
            return ActionResult(ok, messages.joinToString(" "))
        }
        for ((index, raw) in planned.withIndex()) {
            if (raw is VoiceCommand.ModMacro) return ActionResult(false, tr("Cancelado."))
            val step = prepare(raw)
            var outcome = gate.submit(step)
            if (outcome is GateOutcome.AskConfirmation) {
                outcome = if (confirm(outcome.command)) gate.confirm() else gate.cancel()
            }
            when (outcome) {
                is GateOutcome.Execute -> {
                    val result = execute(outcome)
                    messages += result.message
                    if (!result.ok) return stop(false, index)
                }
                is GateOutcome.Cancelled -> {
                    messages += tr("Cancelado.")
                    return stop(true, index)
                }
                else -> {
                    messages += tr("Cancelado.")
                    return stop(false, index)
                }
            }
        }
        return ActionResult(true, messages.joinToString(" "))
    }
}
