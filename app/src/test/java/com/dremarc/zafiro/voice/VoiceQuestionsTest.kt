package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceQuestionsTest {

    @Test
    fun ordinaryQuestionsReachTheAi() {
        listOf(
            "what is the square root of 10",
            "qual é a raiz quadrada de 10",
            "quelle est la racine carrée de 10",
            "quién escribió el Quijote",
            "explícame qué es un agujero negro",
            "cómo se hace el arroz",
            "tell me a joke",
            "tell me a fact that will surprise me",
            "escribe un poema que hable del mar",
            "write a story that has a dragon",
            "escribe una función en python que ordene una lista",
            "write a function that reverses a string",
            "qué es un temporizador",
            "cómo funciona una alarma de humo",
        ).forEach { assertNull(it, CommandParser.parse(it)) }
    }

    @Test
    fun simpleMathIsAnsweredOnThePhoneNotByTheAi() {
        listOf("la raíz cuadrada de 10", "cuánto es 15 por 8").forEach {
            val command = CommandParser.parse(it)
            assertTrue("$it -> $command", command is VoiceCommand.LocalAsk)
        }
        // Formas más largas: o las responde el teléfono o llegan a la IA, pero nunca son una acción.
        listOf(
            "¿Cuál es la raíz cuadrada de 10?",
            "Zafiro, dime la raíz cuadrada de 10",
            "¿Puedes decirme la raíz cuadrada de 10?",
        ).forEach {
            val command = CommandParser.parse(it)
            assertTrue("$it -> $command", command == null || command is VoiceCommand.LocalAsk)
        }
    }

    @Test
    fun messagesStillWork() {
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Ana", "llego tarde"),
            CommandParser.parse("dile a Ana que llego tarde"),
        )
        listOf(
            "escribe a Ana que llego tarde",
            "escribe un mensaje a Ana que llego tarde",
            "write a message to Ana saying llego tarde",
            "send a text to Ana saying llego tarde",
            "text Ana that llego tarde",
            "tell Ana that llego tarde",
        ).forEach {
            val command = CommandParser.parse(it) as VoiceCommand.SendMessage
            assertEquals(it, "Ana" to "llego tarde", command.contact to command.text)
        }
    }

    private val answer = "La raíz cuadrada de 10 es aproximadamente 3,16."

    @Test
    fun plainProseIsSpokenWithoutTheProviderMark() {
        assertEquals(VoiceCommand.Reply(answer), AiActionParser.interpret("$answer\n\n_vía Groq_"))
        assertEquals(VoiceCommand.Reply(answer), AiActionParser.interpret("**$answer**"))
        assertEquals(VoiceCommand.Reply(answer), AiActionParser.interpret("$answer\n\n_vía mi_proveedor_"))
    }

    @Test
    fun replyJsonIsCleanedForSpeech() {
        assertEquals(
            VoiceCommand.Reply(answer),
            AiActionParser.interpret("""{"action":"reply","args":{"text":"$answer"}}""" + "\n\n_vía Gemini_"),
        )
    }

    @Test
    fun markdownIsStrippedButArithmeticSurvives() {
        assertEquals(
            "Pasos Uno: mira esto Dos: 5*8*2 son 80",
            AiActionParser.speakable("## Pasos\n- *Uno*: mira [esto](https://example.com)\n- `Dos`: 5*8*2 son __80__"),
        )
        assertEquals("usa el conjunto {1, 2}", AiActionParser.speakable("usa el conjunto {1, 2}"))
    }

    @Test
    fun longAnswersAreBounded() {
        val spoken = AiActionParser.speakable("Una frase corta. ".repeat(200))
        assertTrue(spoken.length <= AiActionParser.MAX_REPLY_CHARS)
        assertTrue(spoken.endsWith("."))
    }

    @Test
    fun brokenJsonIsNeitherExecutedNorReadAloud() {
        listOf(
            """{"action": "call", "args": {"contact": "Ana""",
            """```json
{"action":"send_message","args":{"contact":"Ana"
```""",
            """Claro: {"action":"call","args":{}}""",
            """"action": "call", "args": {"contact": "Ana"}""",
            """{"action":"reply","args":{"text":"la raíz es""",
            """{"action":"none","args":{}}""",
            "Claro: {'action': 'call', 'args': {'contact': 'Ana'}}",
            "Claro: {action: call, args: {contact: Ana}}",
            """[{"action":"call" """,
            "   ",
            "_vía Groq_",
        ).forEach { assertNull(it, AiActionParser.interpret(it)) }
    }

    @Test
    fun proseStartingWithALinkIsSpoken() {
        assertEquals(VoiceCommand.Reply("Wikipedia lo explica"), AiActionParser.interpret("[Wikipedia](https://example.com) lo explica"))
    }

    @Test
    fun proseThatNamesAnActionNeverActs() {
        val reply = AiActionParser.interpret("Voy a llamar a Ana y enviar un mensaje.")
        assertTrue(reply is VoiceCommand.Reply)
    }

    @Test fun doubleEscapedReplyTextIsCleaned() {
        val raw = """{"action":"reply","args":{"text":"mar,\\nolas que \\\"cantan\\\"\\ty van"}}"""
        assertEquals(VoiceCommand.Reply("mar, olas que \"cantan\" y van"), AiActionParser.interpret(raw))
        assertEquals(VoiceCommand.Reply("uno dos"), AiActionParser.interpret("""uno\ndos"""))
    }

    @Test fun messageBodiesKeepTheirBackslashes() {
        val raw = """{"action":"send_message","args":{"channel":"sms","contact":"Ana","text":"a\\nb"}}"""
        assertEquals("""a\nb""", (AiActionParser.interpret(raw) as VoiceCommand.SendMessage).text)
    }
}
