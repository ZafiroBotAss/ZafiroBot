package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatCommandsTest {
    @Test
    fun `orders to open apps and write messages are recognised`() {
        listOf("abre whatsapp", "Zafiro abre la cámara", "manda un mensaje a mi mamá diciéndole que ya llego", "envíale a mi mamá que voy tarde")
            .forEach { assertTrue(it, ChatCommands.matches(it)) }
        listOf("hola", "cómo abro una cuenta?", "escribe un poema que hable del mar")
            .forEach { assertFalse(it, ChatCommands.matches(it)) }
    }

    @Test
    fun `questions the phone answers itself are commands in the chat too`() {
        listOf("cuanto es 1+1", "qué hora es", "¿Qué hora es?", "pon un cronómetro", "lee mis chats de whatsapp")
            .forEach { assertTrue(it, ChatCommands.matches(it)) }
    }

    @Test
    fun `mum is found under her usual contact names`() {
        val rows = listOf(ResolvedContact("Marco", "1"), ResolvedContact("Madre", "2"))
        val found = ContactResolver.aliases("mi mama").firstNotNullOfOrNull { ContactResolver.pick(rows, it) }
        assertEquals("2", found?.number)
    }
}
