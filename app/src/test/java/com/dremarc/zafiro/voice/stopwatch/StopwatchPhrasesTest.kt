package com.dremarc.zafiro.voice.stopwatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StopwatchPhrasesTest {
    private fun check(cmd: StopwatchCommand, vararg phrases: String) =
        phrases.forEach { assertEquals(it, cmd, StopwatchPhrases.parse(it)) }

    @Test
    fun positives() {
        check(StopwatchCommand.START, "pon un cronómetro", "Pon un cronómetro.", "inicia el cronómetro", "empieza el cronómetro", "arranca el cronómetro", "Zafiro, pon un cronómetro por favor")
        check(StopwatchCommand.PAUSE, "pausa el cronómetro", "pausa el cronometro")
        check(StopwatchCommand.RESUME, "sigue el cronómetro", "reanuda el cronómetro", "continúa el cronómetro")
        check(StopwatchCommand.RESET, "reinicia el cronómetro", "resetea el cronómetro")
        check(StopwatchCommand.STOP, "para el cronómetro", "detén el cronómetro", "termina el cronómetro")
        check(StopwatchCommand.STATUS, "cuánto lleva el cronómetro", "cuánto tiempo lleva", "cuánto marca", "cuánto marca el cronómetro")
    }

    @Test
    fun `timers stay timers`() {
        listOf("cronómetro de 30 segundos", "pon un cronómetro de 5 minutos", "pon un temporizador de un minuto", "pon un temporizador")
            .forEach { assertNull(it, StopwatchPhrases.parse(it)) }
    }

    @Test
    fun `unrelated and embedded`() {
        listOf("dile a ana que pare el cronómetro", "", "hola", "qué va", "pon música", "pausa", "para", "qué hora es")
            .forEach { assertNull(it, StopwatchPhrases.parse(it)) }
    }
}
