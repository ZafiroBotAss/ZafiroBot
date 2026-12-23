package com.dremarc.zafiro.data.localai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebNeedTest {
    @Test
    fun `hard or current questions go to the internet`() {
        listOf("quién ganó el mundial", "explícame qué es un límite", "precio del dólar hoy", "busca noticias de Perú")
            .forEach { assertTrue(it, WebNeed.matches(it)) }
    }

    @Test
    fun `easy and personal questions stay on the phone`() {
        listOf("hola", "cuanto es 1+1", "capital de Perú", "qué tengo mañana", "cuál es mi color favorito", "por qué me duele la cabeza", "abre WhatsApp")
            .forEach { assertFalse(it, WebNeed.matches(it)) }
    }
}
