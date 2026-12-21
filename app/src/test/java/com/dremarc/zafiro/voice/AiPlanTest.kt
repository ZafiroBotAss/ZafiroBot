package com.dremarc.zafiro.voice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPlanTest {
    private val open = """{"action":"open_app","args":{"app":"calculadora"}}"""
    private val reply = """{"action":"reply","args":{"text":"**345**"}}"""
    private val call = """{"action":"call","args":{"contact":"Ana"}}"""

    private fun plan(vararg actions: String) = AiActionParser.interpret("""{"actions":[${actions.joinToString(",")}]}""")

    @Test fun severalActionsKeepTheirOrderAndCleanReplies() = assertEquals(
        VoiceCommand.ModMacro(AiActionParser.AI_PLAN, listOf(VoiceCommand.Reply("345"), VoiceCommand.OpenApp("calculadora"))),
        plan(reply, open),
    )

    @Test fun planIsLimitedAndStrict() {
        assertEquals(VoiceCommand.OpenApp("calculadora"), plan(open))
        assertEquals(3, (plan(open, open, open, call) as VoiceCommand.ModMacro).steps.size)
        assertNull(plan(open, """{"action":"format_disk","args":{}}"""))
        assertNull(plan())
    }

    @Test fun compoundRequestsGoToTheAi() {
        val local = VoiceCommand.OpenApp("calculadora")
        assertTrue(AiActionParser.needsPlan(local, "abre la calculadora y además dime cuánto es 15 por 23"))
        assertTrue(AiActionParser.needsPlan(local, "open the calculator and tell me 15 times 23"))
        assertFalse(AiActionParser.needsPlan(local, "abre la calculadora"))
        assertFalse(AiActionParser.needsPlan(VoiceCommand.PlayMusic("tú y yo"), "pon tú y yo"))
        val message = VoiceCommand.SendMessage(MessageChannel.SMS, "Ana", "ven y dime")
        assertFalse(AiActionParser.needsPlan(message, "manda a Ana ven y dime"))
    }

    private fun run(steps: List<VoiceCommand>, accept: Boolean, failOpen: Boolean = false): Pair<List<VoiceCommand>, ActionResult> {
        val done = mutableListOf<VoiceCommand>()
        val result = runBlocking {
            ModMacroRunner.run(
                steps, ConfirmationGate(), prepare = { it }, confirm = { accept },
                execute = {
                    assertTrue(it.isAllowed())
                    done += it.command
                    ActionResult(!(failOpen && it.command is VoiceCommand.OpenApp), (it.command as? VoiceCommand.Reply)?.text ?: "ok")
                },
                keepReplies = true,
            )
        }
        return done to result
    }

    @Test fun sensitiveStepsStillAskAndTheReplyIsAlwaysSpoken() {
        val steps = listOf(VoiceCommand.Call("Ana", "1"), VoiceCommand.Reply("345"))
        val (done, result) = run(steps, accept = false)
        assertTrue(done.isEmpty())
        assertTrue(result.message.endsWith("345"))
        assertEquals(steps, run(steps, accept = true).first)
        val failed = run(listOf(VoiceCommand.OpenApp("x"), VoiceCommand.Reply("345")), accept = true, failOpen = true).second
        assertEquals("ok 345", failed.message)
    }
}
