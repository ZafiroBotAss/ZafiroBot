package com.dremarc.zafiro.voice.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalQuestionsTest {
    private fun ask(text: String) = LocalQuestions.parse(text)

    @Test
    fun timeQuestions() {
        listOf("¿Qué hora es?", "dime la hora", "Oye, ¿qué hora tengo?", "por favor, dime qué hora es", "qué hora es por favor", "Zafiro, qué hora es ahora mismo")
            .forEach { assertEquals(it, LocalQuestion.Time, ask(it)) }
    }

    @Test
    fun dateQuestions() {
        listOf("qué día es hoy", "¿A cuánto estamos?", "qué fecha es", "¿En qué fecha estamos?", "me dices la fecha de hoy")
            .forEach { assertEquals(it, LocalQuestion.Date, ask(it)) }
    }

    @Test
    fun batteryQuestions() {
        listOf("cuánta batería tengo", "¿Cuánta batería queda?", "cómo está la batería", "dime la batería")
            .forEach { assertEquals(it, LocalQuestion.Battery(), ask(it)) }
        assertEquals(LocalQuestion.Battery(asksCharging = true), ask("¿Estoy cargando?"))
    }

    @Test
    fun calendarQuestions() {
        assertEquals(LocalQuestion.Calendar(CalendarDay.TODAY), ask("¿Qué tengo hoy en el calendario?"))
        assertEquals(LocalQuestion.Calendar(CalendarDay.TOMORROW), ask("qué tengo mañana en el calendario"))
        assertEquals(LocalQuestion.Calendar(CalendarDay.TODAY), ask("qué eventos tengo hoy"))
        assertEquals(LocalQuestion.Calendar(CalendarDay.UPCOMING), ask("qué eventos tengo"))
        assertEquals(LocalQuestion.Calendar(CalendarDay.NEXT), ask("cuál es mi próximo evento"))
    }

    @Test
    fun mathQuestions() {
        assertEquals(LocalQuestion.Math("15 por 4"), ask("cuánto es 15 por 4"))
        assertEquals(LocalQuestion.Math("15 + 4"), ask("15 + 4"))
        assertEquals(LocalQuestion.Math("100 entre 5"), ask("¿Cuánto es 100 entre 5?"))
        assertEquals(LocalQuestion.Math("raiz de 81"), ask("raíz de 81"))
        assertEquals(LocalQuestion.Math("el 20% de 50"), ask("el 20% de 50"))
        assertEquals(LocalQuestion.Math("quince por cuatro"), ask("cuánto es quince por cuatro"))
        assertEquals(LocalQuestion.Math("2.5 por 2"), ask("cuánto es 2,5 por 2"))
        assertEquals(LocalQuestion.Math("5 mas 3 veces 2"), ask("cuánto es 5 más 3 veces 2"))
    }

    @Test
    fun everythingElseGoesOn() {
        listOf(
            "qué hora es en Tokio", "pon una alarma a las 7", "cuánto cuesta el dólar", "cuánto es el pasaje a Cusco",
            "qué día nací yo", "ayúdame con mi tarea de matemáticas", "cuánto es 5", "qué tengo hoy", "hola", "dime", "", "   ",
            "cuéntame un chiste", "qué batería tiene el iPhone 15", "a cuánto estamos del dólar",
        ).forEach { assertNull(it, ask(it)) }
    }
}
