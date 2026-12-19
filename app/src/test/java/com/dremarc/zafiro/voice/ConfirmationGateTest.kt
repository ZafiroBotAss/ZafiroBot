package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmationGateTest {
    private val call = VoiceCommand.Call("Ana", "600111222", "Ana")
    private val whatsapp = VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Ana", "hola", "600111222", "Ana")
    private val sms = VoiceCommand.SendMessage(MessageChannel.SMS, "Ana", "hola")

    @Test fun onlyCallsAndMessagesNeedConfirmation() {
        assertTrue(call.requiresConfirmation())
        assertTrue(whatsapp.requiresConfirmation())
        assertTrue(sms.requiresConfirmation())
        listOf(
            VoiceCommand.OpenApp("x"), VoiceCommand.SetAlarm(7, 0), VoiceCommand.SetTimer(60),
            VoiceCommand.Navigate("x"), VoiceCommand.WebSearch("x"), VoiceCommand.PlayMusic("x"),
            VoiceCommand.ListApps, VoiceCommand.ReadNotifications, VoiceCommand.Reply("x"), VoiceCommand.Unknown("x"),
        ).forEach { assertTrue("$it", !it.requiresConfirmation()) }
    }

    @Test fun sensitiveCommandIsHeldUntilConfirmed() {
        val gate = ConfirmationGate()
        assertEquals(GateOutcome.AskConfirmation(call), gate.submit(call))
        assertEquals(call, gate.pending)
        assertEquals(GateOutcome.Execute(call, confirmed = true), gate.confirm())
        assertNull(gate.pending)
    }

    @Test fun safeCommandExecutesImmediately() {
        val gate = ConfirmationGate()
        val open = VoiceCommand.OpenApp("Spotify")
        assertEquals(GateOutcome.Execute(open), gate.submit(open))
        assertNull(gate.pending)
    }

    @Test fun cancelDiscardsAndCannotBeConfirmedLater() {
        val gate = ConfirmationGate()
        gate.submit(whatsapp)
        assertEquals(GateOutcome.Cancelled(whatsapp), gate.cancel())
        assertEquals(GateOutcome.Nothing, gate.confirm())
    }

    @Test fun confirmWithoutPendingDoesNothing() {
        assertEquals(GateOutcome.Nothing, ConfirmationGate().confirm())
        assertEquals(GateOutcome.Nothing, ConfirmationGate().answer("sí"))
    }

    @Test fun spokenYesConfirmsAndNoCancels() {
        val gate = ConfirmationGate()
        gate.submit(call)
        assertEquals(GateOutcome.Execute(call, confirmed = true), gate.answer("sí"))
        gate.submit(call)
        assertEquals(GateOutcome.Cancelled(call), gate.answer("no"))
    }

    @Test fun unclearAnswerKeepsPendingWithoutExecuting() {
        val gate = ConfirmationGate()
        gate.submit(call)
        assertEquals(GateOutcome.Unclear(call), gate.answer("a lo mejor"))
        assertEquals(call, gate.pending)
        assertEquals(GateOutcome.Unclear(call), gate.answer("llama a Pedro y dile que sí"))
        assertEquals(call, gate.pending)
    }

    @Test fun newCommandReplacesPendingOne() {
        val gate = ConfirmationGate()
        gate.submit(call)
        gate.submit(whatsapp)
        assertEquals(whatsapp, gate.pending)
        gate.submit(VoiceCommand.OpenApp("x"))
        assertNull(gate.pending)
    }

    @Test fun confirmedOnlyOnce() {
        val gate = ConfirmationGate()
        gate.submit(call)
        gate.confirm()
        assertEquals(GateOutcome.Nothing, gate.confirm())
    }

    @Test fun unconfirmedSensitiveExecuteIsRejected() {
        assertTrue(!GateOutcome.Execute(call).isAllowed())
        assertTrue(!GateOutcome.Execute(whatsapp).isAllowed())
        assertTrue(GateOutcome.Execute(call, confirmed = true).isAllowed())
        assertTrue(GateOutcome.Execute(VoiceCommand.OpenApp("x")).isAllowed())
    }

    @Test fun submitNeverExecutesSensitiveCommands() {
        val gate = ConfirmationGate()
        listOf(call, whatsapp, sms).forEach { assertTrue(gate.submit(it) is GateOutcome.AskConfirmation) }
    }
}
