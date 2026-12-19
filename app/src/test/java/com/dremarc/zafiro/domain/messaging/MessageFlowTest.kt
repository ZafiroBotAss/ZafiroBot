package com.dremarc.zafiro.domain.messaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageFlowTest {

    private val errors = FlowErrors(
        empty = "vacio",
        noDefaultRecipient = "sin-defecto",
        unknownRecipient = { "desconocido $it" },
    )
    private val ready = ParsedMessage.Ready("1", "Ana", "hola")
    private val outgoing = OutgoingMessage("1", "Ana", "hola")

    @Test
    fun undoWindowIsThreeSeconds() {
        assertEquals(3000L, MessageFlow.UNDO_MILLIS)
    }

    @Test
    fun happyPath() {
        var state: MessageState = MessageState.Idle
        state = MessageFlow.startListening(state)
        assertEquals(MessageState.Listening, state)
        state = MessageFlow.submit(MessageFlow.stopListening(state), ready, errors)
        assertEquals(MessageState.PendingUndo(outgoing), state)
        state = MessageFlow.confirm(state)
        assertEquals(MessageState.Sending(outgoing), state)
        state = MessageFlow.finish(state, Result.success(Unit), "fallo")
        assertEquals(MessageState.Sent, state)
        assertEquals(MessageState.Idle, MessageFlow.dismiss(state))
    }

    @Test
    fun undoReturnsToIdleAndBlocksConfirm() {
        val pending = MessageFlow.submit(MessageState.Idle, ready, errors)
        val undone = MessageFlow.undo(pending)
        assertEquals(MessageState.Idle, undone)
        assertEquals(MessageState.Idle, MessageFlow.confirm(undone))
    }

    @Test
    fun undoDoesNothingOnceSending() {
        val sending = MessageState.Sending(outgoing)
        assertEquals(sending, MessageFlow.undo(sending))
    }

    @Test
    fun secondSubmitWhileBusyIsIgnored() {
        val pending = MessageState.PendingUndo(outgoing)
        assertEquals(pending, MessageFlow.submit(pending, ParsedMessage.Ready("2", null, "otro"), errors))
        val sending = MessageState.Sending(outgoing)
        assertEquals(sending, MessageFlow.submit(sending, ready, errors))
        assertEquals(pending, MessageFlow.startListening(pending))
    }

    @Test
    fun failureCarriesMessageOrFallback() {
        val sending = MessageState.Sending(outgoing)
        assertEquals(MessageState.Error("boom"), MessageFlow.finish(sending, Result.failure(Exception("boom")), "fallo"))
        assertEquals(MessageState.Error("fallo"), MessageFlow.finish(sending, Result.failure(Exception()), "fallo"))
    }

    @Test
    fun finishIgnoredWhenNotSending() {
        assertEquals(MessageState.Idle, MessageFlow.finish(MessageState.Idle, Result.success(Unit), "fallo"))
    }

    @Test
    fun parseProblemsBecomeErrors() {
        assertEquals(MessageState.Error("vacio"), MessageFlow.submit(MessageState.Idle, ParsedMessage.Empty, errors))
        assertEquals(MessageState.Error("sin-defecto"), MessageFlow.submit(MessageState.Idle, ParsedMessage.NoDefaultRecipient, errors))
        assertEquals(
            MessageState.Error("desconocido Pedro"),
            MessageFlow.submit(MessageState.Idle, ParsedMessage.UnknownRecipient("Pedro"), errors),
        )
        assertTrue(MessageFlow.dismiss(MessageState.Error("x")) == MessageState.Idle)
    }
}
