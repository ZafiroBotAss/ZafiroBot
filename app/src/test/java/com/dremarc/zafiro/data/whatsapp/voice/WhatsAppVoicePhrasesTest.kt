package com.dremarc.zafiro.data.whatsapp.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppVoicePhrasesTest {
    private fun p(t: String) = WhatsAppVoicePhrases.parse(t)

    @Test
    fun readAll() {
        for (t in listOf(
            "lee mis chats de WhatsApp", "Lee mis mensajes de WhatsApp.", "lee WhatsApp", "léeme los mensajes de whatsapp",
            "por favor lee mis chats de WhatsApp",
        )) assertEquals(t, WhatsAppVoiceCommand.ReadAll, p(t))
    }

    @Test
    fun readFrom() {
        assertEquals(WhatsAppVoiceCommand.ReadFrom("Ana Demo"), p("qué me escribió Ana Demo"))
        assertEquals(WhatsAppVoiceCommand.ReadFrom("mi mamá"), p("¿Qué me dijo mi mamá?"))
        assertEquals(WhatsAppVoiceCommand.ReadFrom("Ana Demo"), p("qué me escribió Ana Demo por WhatsApp"))
        assertEquals(WhatsAppVoiceCommand.ReadFrom("Ana Demo"), p("qué me escribió Ana Demo ayer"))
        assertEquals(WhatsAppVoiceCommand.ReadFrom("Ana Demo"), p("tengo mensajes de Ana Demo"))
    }

    @Test
    fun count() {
        for (t in listOf("cuántos mensajes tengo", "tengo mensajes nuevos en WhatsApp", "cuántos mensajes nuevos tengo en WhatsApp", "tengo mensajes de WhatsApp"))
            assertEquals(t, WhatsAppVoiceCommand.CountUnread, p(t))
    }

    @Test
    fun reply() {
        assertEquals(WhatsAppVoiceCommand.ReplyTo("mi mamá", "llego tarde"), p("responde a mi mamá que llego tarde"))
        assertEquals(WhatsAppVoiceCommand.ReplyTo("Ana Demo", "Vale, Gracias"), p("contéstale a Ana Demo que Vale, Gracias"))
        assertEquals(WhatsAppVoiceCommand.ReplyTo("Ana Demo", "ok"), p("respóndele a Ana Demo por WhatsApp que ok"))
        assertEquals(WhatsAppVoiceCommand.ReplyTo("Ana Demo", "que sí"), p("contesta a Ana Demo que que sí"))
    }

    @Test
    fun negatives() {
        for (t in listOf(
            "qué me escribió mi jefe en el correo", "qué me dijo Ana Demo por sms", "lee mis mensajes", "lee mis mensajes de texto",
            "dile a Ana Demo por WhatsApp que llego tarde", "dile a Ana Demo que llego tarde", "tengo mensajes de Ana Demo en el correo",
            "responde a Ana Demo", "responde a que", "", "abre WhatsApp", "qué hora es", "tengo mensajes nuevos",
            "qué me escribió", "responde a Ana Demo que",
        )) assertNull(t, p(t))
    }
}
