package com.dremarc.zafiro.data.localai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilitiesTest {
    @Test
    fun `recognises questions about what Zafiro can do`() {
        listOf("¿qué puedes hacer?", "hola, qué sabes hacer", "en qué me puedes ayudar", "con qué me ayudas", "para qué sirves", "quién eres", "¿Qué más puedes hacer?", "¿puedes mandar un WhatsApp a mi mamá?", "¿me puedes poner una alarma a las 7?")
            .forEach { assertTrue(it, Capabilities.matches(it)) }
        listOf("qué puedes hacer con harina y huevos", "quién es Einstein", "hola", "en qué año estamos")
            .forEach { assertFalse(it, Capabilities.matches(it)) }
    }
}
