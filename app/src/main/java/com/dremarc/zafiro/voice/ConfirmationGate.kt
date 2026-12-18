package com.dremarc.zafiro.voice

/** Resultado de pasar una orden o una respuesta de voz por la puerta de confirmación. */
sealed interface GateOutcome {
    /** Ejecutar ya. */
    data class Execute(val command: VoiceCommand) : GateOutcome

    /** Mostrar y leer la confirmación; no se ejecuta nada todavía. */
    data class AskConfirmation(val command: VoiceCommand) : GateOutcome

    /** La orden pendiente se descartó. */
    data class Cancelled(val command: VoiceCommand) : GateOutcome

    /** Hay una confirmación pendiente y no se entendió sí ni no. */
    data class Unclear(val command: VoiceCommand) : GateOutcome

    /** No había nada pendiente. */
    data object Nothing : GateOutcome
}

/**
 * Garantiza que una orden con [requiresConfirmation] solo sale hacia [GateOutcome.Execute]
 * tras un [confirm] explícito (botón o "sí" dicho). Una orden nueva reemplaza a la pendiente.
 */
class ConfirmationGate {
    var pending: VoiceCommand? = null
        private set

    fun submit(command: VoiceCommand): GateOutcome =
        if (command.requiresConfirmation()) {
            pending = command
            GateOutcome.AskConfirmation(command)
        } else {
            pending = null
            GateOutcome.Execute(command)
        }

    fun confirm(): GateOutcome {
        val command = pending ?: return GateOutcome.Nothing
        pending = null
        return GateOutcome.Execute(command)
    }

    fun cancel(): GateOutcome {
        val command = pending ?: return GateOutcome.Nothing
        pending = null
        return GateOutcome.Cancelled(command)
    }

    /** Interpreta lo dicho mientras hay una confirmación pendiente. */
    fun answer(utterance: String): GateOutcome {
        val command = pending ?: return GateOutcome.Nothing
        return when (CommandParser.affirmation(utterance)) {
            true -> confirm()
            false -> cancel()
            null -> GateOutcome.Unclear(command)
        }
    }
}
