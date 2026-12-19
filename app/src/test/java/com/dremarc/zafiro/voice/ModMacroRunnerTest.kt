package com.dremarc.zafiro.voice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModMacroRunnerTest {

    private val message = VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Ana", "llego tarde", number = "34600000000")
    private val steps = listOf(VoiceCommand.OpenApp("spotify"), message)

    private fun run(answer: Boolean, gate: ConfirmationGate = ConfirmationGate()): Triple<ActionResult, List<VoiceCommand>, List<GateOutcome.Execute>> {
        val asked = mutableListOf<VoiceCommand>()
        val executed = mutableListOf<GateOutcome.Execute>()
        val result = runBlocking {
            ModMacroRunner.run(
                steps,
                gate,
                prepare = { it },
                confirm = { asked += it; answer },
                execute = { outcome ->
                    executed += outcome
                    if (outcome.isAllowed()) ActionResult(true, "ok") else ActionResult(false, "bloqueado")
                },
            )
        }
        return Triple(result, asked, executed)
    }

    @Test
    fun messageStepRequiresConfirmation() {
        val (result, asked, executed) = run(answer = false)
        assertEquals(listOf<VoiceCommand>(message), asked)
        assertEquals(listOf<VoiceCommand>(VoiceCommand.OpenApp("spotify")), executed.map { it.command })
        assertTrue(result.ok)
    }

    @Test
    fun confirmedMessageRunsAsConfirmed() {
        val gate = ConfirmationGate()
        val (result, asked, executed) = run(answer = true, gate = gate)
        assertEquals(1, asked.size)
        assertEquals(2, executed.size)
        assertTrue(executed[1].confirmed)
        assertTrue(executed.all { it.isAllowed() })
        assertTrue(result.ok)
        assertNull(gate.pending)
    }

    @Test
    fun nonSensitiveStepsDoNotAsk() {
        val asked = mutableListOf<VoiceCommand>()
        val result = runBlocking {
            ModMacroRunner.run(
                listOf(VoiceCommand.SetTimer(60), VoiceCommand.WebSearch("lofi")),
                ConfirmationGate(),
                prepare = { it },
                confirm = { asked += it; true },
                execute = { ActionResult(true, "ok") },
            )
        }
        assertTrue(asked.isEmpty())
        assertEquals("ok ok", result.message)
    }

    @Test
    fun failedStepStopsMacro() {
        var count = 0
        val result = runBlocking {
            ModMacroRunner.run(
                listOf(VoiceCommand.OpenApp("x"), VoiceCommand.OpenApp("y")),
                ConfirmationGate(),
                prepare = { it },
                confirm = { true },
                execute = { count++; ActionResult(false, "no") },
            )
        }
        assertFalse(result.ok)
        assertEquals(1, count)
    }

    @Test
    fun macroItselfNeverRequiresConfirmationButItsStepsDo() {
        val macro = VoiceCommand.ModMacro("m", steps)
        assertFalse(macro.requiresConfirmation())
        assertTrue(message.requiresConfirmation())
    }
}
