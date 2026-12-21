package com.dremarc.zafiro.voice

import com.dremarc.zafiro.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMemoryTest {
    private var now = 0L
    private val memory = VoiceMemory { now }
    private val answer = VoiceCommand.Reply("Lima")

    @Test fun keepsRequestsAndResultsInOrder() {
        memory.remember("cual es la capital de peru", answer, "Lima")
        assertEquals(listOf(Role.USER, Role.ASSISTANT), memory.history().map { it.role })
        assertEquals(listOf("cual es la capital de peru", "Lima"), memory.history().map { it.text })
    }

    @Test fun boundedExpiringAndClearable() {
        repeat(10) { memory.remember("pregunta $it", answer, "r") }
        assertEquals(VoiceMemory.MAX_TURNS * 2, memory.history().size)
        assertEquals("pregunta 6", memory.history().first().text)
        now += VoiceMemory.IDLE_MS
        assertTrue(memory.history().isEmpty())
        memory.remember("otra", answer, "r")
        memory.clear()
        assertTrue(memory.history().isEmpty())
    }

    @Test fun neverKeepsCallsMessagesOrNotifications() {
        val message = VoiceCommand.SendMessage(MessageChannel.SMS, "Ana", "secreto")
        memory.remember("llama a Ana", VoiceCommand.Call("Ana", "999888777"), "Marcando")
        memory.remember("mandale a Ana secreto", message, "Enviado")
        memory.remember("envíale un mensaje a Ana", answer, "¿Qué le digo?")
        memory.remember("lee mis notificaciones", VoiceCommand.ReadNotifications, "Banco: clave 1")
        memory.remember("a y b", VoiceCommand.ModMacro(AiActionParser.AI_PLAN, listOf(answer, message)), "x")
        memory.remember("macro", VoiceCommand.ModMacro("mod", listOf(answer)), "x")
        assertTrue(memory.history().isEmpty())
    }

    @Test fun hidesLongNumbersInRequests() {
        memory.remember("de quién es el +51 999 888 777", answer, "No lo sé")
        assertEquals("de quién es el …", memory.history().first().text)
    }
}
