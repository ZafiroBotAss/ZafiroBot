package com.dremarc.zafiro.domain.welcome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WelcomeAnswersTest {
    private val fresh = WelcomeState().markWelcomeSeen(true)
    private val all = WelcomeStep.entries.fold(fresh) { s, step -> s.complete(step) }

    @Test
    fun `capability phrases answer with the next step button`() {
        listOf("¿Qué puedes hacer?", "para qué sirves", "Quién eres", "oye zafiro, qué puedes hacer", "hola ¡quién eres!").forEach {
            val a = WelcomeAnswers.answer(it, fresh)
            assertEquals(it, WelcomeTexts.ANSWER_CAPABILITY, a?.text)
            assertEquals(AnswerButton("Abrir Radar", AnswerAction.OPEN_RADAR), a?.button)
        }
        assertEquals(AnswerAction.OPEN_VOICE, WelcomeAnswers.answer("qué puedes hacer", fresh.complete(WelcomeStep.RADAR))?.button?.action)
    }

    @Test
    fun `capability answer has no button for step d or when all done`() {
        val d = fresh.complete(WelcomeStep.RADAR).complete(WelcomeStep.SPEAK).complete(WelcomeStep.REMINDER)
        assertNull(WelcomeAnswers.answer("quién eres", d)?.button)
        assertNull(WelcomeAnswers.answer("quién eres", all)?.button)
        assertNotNull(WelcomeAnswers.answer("quién eres", all))
    }

    @Test
    fun `help phrases give the first undone step even if the list is hidden`() {
        listOf("no sé qué hacer", "ayuda", "Ayúdame", "¿cómo te uso?", "cómo funcionas", "por dónde empiezo", "¿Y después?", "zafiro ayuda").forEach {
            assertEquals(it, WelcomeTexts.NEXT_RADAR, WelcomeAnswers.answer(it, WelcomeState())?.text)
        }
        val s = fresh.complete(WelcomeStep.RADAR).dismissList()
        val a = WelcomeAnswers.answer("ayuda", s)!!
        assertEquals(WelcomeTexts.NEXT_SPEAK, a.text)
        assertEquals(AnswerButton("Hablar con Zafiro", AnswerAction.OPEN_VOICE), a.button)
    }

    @Test
    fun `next step texts per step`() {
        val steps = WelcomeStep.entries
        val texts = listOf(WelcomeTexts.NEXT_RADAR, WelcomeTexts.NEXT_SPEAK, WelcomeTexts.NEXT_REMINDER, WelcomeTexts.NEXT_TYPE_APP)
        steps.forEachIndexed { i, step ->
            val state = steps.take(i).fold(fresh) { s, x -> s.complete(x) }
            assertEquals(texts[i], WelcomeAnswers.answer("ayuda", state)?.text)
            assertEquals(texts[i], WelcomeTexts.nextStep(step)?.text)
        }
        assertEquals("Empieza por el Radar. Ahí ves el clima, el dólar y el próximo feriado.", WelcomeTexts.NEXT_RADAR)
        assertNull(WelcomeTexts.nextStep(WelcomeStep.TYPE_APP)?.buttonLabel)
        assertNull(WelcomeTexts.nextStep(null))
    }

    @Test
    fun `all done gives the closing text and no button`() {
        val a = WelcomeAnswers.answer("y después", all)!!
        assertEquals(WelcomeTexts.ALL_DONE, a.text)
        assertNull(a.button)
    }

    @Test
    fun `guide phrases show the guide again`() {
        listOf("muéstrame la guía", "Los primeros pasos", "¡muéstrame la guía!").forEach {
            val a = WelcomeAnswers.answer(it, all)!!
            assertEquals("Listo, la guía está otra vez en Inicio.", a.text)
            assertEquals(AnswerButton("Ver guía", AnswerAction.SHOW_GUIDE), a.button)
        }
    }

    @Test
    fun `whole sentence only, the rest goes to the AI`() {
        listOf(
            "ayúdame con mi tarea", "qué puedes hacer con harina y huevos", "quién eres tú para decirme eso",
            "ayuda con mi tarea de mates", "cómo funciona un motor", "hola", "", "y después de la cena qué hago",
            "dame los primeros pasos para correr",
        ).forEach { assertNull(it, WelcomeAnswers.answer(it, fresh)) }
    }

    @Test
    fun `next step skips skipped steps`() {
        val s = fresh.skip(WelcomeStep.RADAR)
        assertEquals(WelcomeTexts.NEXT_SPEAK, WelcomeAnswers.answer("ayuda", s)?.text)
        val allResolved = WelcomeStep.entries.fold(fresh) { acc, step -> acc.skip(step) }
        assertEquals(WelcomeTexts.ALL_DONE, WelcomeAnswers.answer("ayuda", allResolved)?.text)
    }
}
