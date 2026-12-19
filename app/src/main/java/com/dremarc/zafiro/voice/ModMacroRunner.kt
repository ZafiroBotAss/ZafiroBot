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
    ): ActionResult {
        if (steps.isEmpty()) return ActionResult(false, tr("No he entendido la orden."))
        val messages = mutableListOf<String>()
        for (raw in steps.take(MAX_STEPS)) {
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
                    if (!result.ok) return ActionResult(false, messages.joinToString(" "))
                }
                is GateOutcome.Cancelled -> {
                    messages += tr("Cancelado.")
                    return ActionResult(true, messages.joinToString(" "))
                }
                else -> return ActionResult(false, (messages + tr("Cancelado.")).joinToString(" "))
            }
        }
        return ActionResult(true, messages.joinToString(" "))
    }
}
