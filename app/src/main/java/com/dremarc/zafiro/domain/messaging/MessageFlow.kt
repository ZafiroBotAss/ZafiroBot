package com.dremarc.zafiro.domain.messaging

data class OutgoingMessage(val recipientId: String, val recipientName: String?, val text: String)

sealed interface MessageState {
    data object Idle : MessageState
    data object Listening : MessageState
    data class PendingUndo(val message: OutgoingMessage) : MessageState
    data class Sending(val message: OutgoingMessage) : MessageState
    data object Sent : MessageState
    data class Error(val message: String) : MessageState
}

object MessageFlow {
    const val UNDO_MILLIS = 3000L

    fun busy(state: MessageState): Boolean = state is MessageState.PendingUndo || state is MessageState.Sending

    fun startListening(state: MessageState): MessageState = if (busy(state)) state else MessageState.Listening

    fun stopListening(state: MessageState): MessageState =
        if (state is MessageState.Listening) MessageState.Idle else state

    fun submit(state: MessageState, parsed: ParsedMessage, errors: FlowErrors): MessageState {
        if (busy(state)) return state
        return when (parsed) {
            is ParsedMessage.Ready -> MessageState.PendingUndo(OutgoingMessage(parsed.recipientId, parsed.recipientName, parsed.text))
            is ParsedMessage.UnknownRecipient -> MessageState.Error(errors.unknownRecipient(parsed.name))
            ParsedMessage.Empty -> MessageState.Error(errors.empty)
            ParsedMessage.NoDefaultRecipient -> MessageState.Error(errors.noDefaultRecipient)
        }
    }

    fun undo(state: MessageState): MessageState = if (state is MessageState.PendingUndo) MessageState.Idle else state

    fun confirm(state: MessageState): MessageState =
        if (state is MessageState.PendingUndo) MessageState.Sending(state.message) else state

    fun finish(state: MessageState, result: Result<Unit>, fallbackError: String): MessageState {
        if (state !is MessageState.Sending) return state
        return result.fold(
            onSuccess = { MessageState.Sent },
            onFailure = { MessageState.Error(it.message?.takeIf(String::isNotBlank) ?: fallbackError) },
        )
    }

    fun dismiss(state: MessageState): MessageState =
        if (state is MessageState.Sent || state is MessageState.Error) MessageState.Idle else state
}

class FlowErrors(
    val empty: String,
    val noDefaultRecipient: String,
    val unknownRecipient: (String) -> String,
)
