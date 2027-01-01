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
        // Lo que se dice con voz corta: un solo «Listo» (null marca su sitio) con los detalles no vacíos,
        // y las respuestas y avisos tal cual, en su orden.
        val brief = mutableListOf<String?>()
        val details = mutableListOf<String>()
        var listoPlaced = false
        fun finished(ok: Boolean): ActionResult {
            val spoken = if (!listoPlaced) null
            else brief.joinToString(" ") { it ?: SpokenDetail.listo(details.joinToString(", ")) }
            return ActionResult(ok, messages.joinToString(" "), spoken = spoken)
        }
        val planned = steps.take(MAX_STEPS)
        fun stop(ok: Boolean, index: Int): ActionResult {
            if (keepReplies) {
                val replies = planned.drop(index + 1).filterIsInstance<VoiceCommand.Reply>().map { it.text }
                messages += replies
                brief += replies
            }
            return finished(ok)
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
                    val detail = result.detail
                    if (detail == null) {
                        brief += result.message
                    } else {
                        if (!listoPlaced) {
                            brief.add(null)
                            listoPlaced = true
                        }
                        if (detail.isNotBlank()) details += detail.trim()
                    }
                    if (!result.ok) return stop(false, index)
                }
                is GateOutcome.Cancelled -> {
                    messages += tr("Cancelado.")
                    brief += tr("Cancelado.")
                    return stop(true, index)
                }
                else -> {
                    messages += tr("Cancelado.")
                    brief += tr("Cancelado.")
                    return stop(false, index)
                }
            }
        }
        return finished(true)
    }
}
