package com.dremarc.zafiro.domain.welcome

import com.dremarc.zafiro.data.localai.LocalPrompt
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.tasks.TASK_RULE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QwenGuideTest {
    private val fresh = WelcomeState().markWelcomeSeen(true)
    private val base = AppSettings.DEFAULT_SYSTEM_PROMPT + "\n\n" + TASK_RULE

    @Test
    fun `block is empty when the guide is not active`() {
        assertEquals("", QwenGuide.block(null))
        assertEquals("", QwenGuide.forState(WelcomeState()))
        assertEquals("", QwenGuide.forState(fresh.dismissList()))
        assertEquals("", QwenGuide.forState(WelcomeStep.entries.fold(fresh) { s, x -> s.complete(x) }))
    }

    @Test
    fun `block carries the next step text`() {
        val block = QwenGuide.block(WelcomeTexts.nextStep(WelcomeStep.SPEAK))
        assertTrue(block.contains("dile solo esto: " + WelcomeTexts.NEXT_SPEAK))
        assertTrue(block.startsWith("Esta persona es nueva en Zafiro."))
        assertTrue(block.endsWith("Máximo dos frases."))
    }

    @Test
    fun `block replaces the capability sentence and is not duplicated`() {
        val prompt = base + "\n\n" + QwenGuide.forState(fresh)
        val system = LocalPrompt.system(prompt)
        assertFalse(system.contains("enumera tus capacidades reales"))
        assertEquals(1, Regex("Esta persona es nueva en Zafiro").findAll(system).count())
        assertFalse(system.contains(QwenGuide.OPEN))
        assertTrue(system.startsWith("Eres Zafiro."))
        assertTrue(system.contains(WelcomeTexts.NEXT_RADAR))
        assertTrue(system.contains("Si no sabes algo o no tienes acceso"))
        assertTrue(system.endsWith("Sin saludos ni emojis."))
    }

    @Test
    fun `without the block the prompt is exactly as before`() {
        assertEquals(LocalPrompt.SHORT, LocalPrompt.system(AppSettings.DEFAULT_SYSTEM_PROMPT))
        assertTrue(LocalPrompt.system(base).contains("enumera tus capacidades reales"))
        assertEquals(LocalPrompt.SHORT + "\n\nEl usuario se llama Ana.", LocalPrompt.system(base + "\n\nEl usuario se llama Ana."))
    }

    @Test
    fun `custom prompt without the default keeps one copy of the block`() {
        val system = LocalPrompt.system("Eres otro.\n\n" + QwenGuide.forState(fresh))
        assertEquals(1, Regex("Esta persona es nueva en Zafiro").findAll(system).count())
        assertFalse(system.contains(QwenGuide.OPEN))
    }

    @Test
    fun `block keeps the system prompt within the budget`() {
        val worst = QwenGuide.forState(fresh.complete(WelcomeStep.RADAR).complete(WelcomeStep.SPEAK))
        val system = LocalPrompt.system(base + "\n\n" + worst)
        assertTrue(system.length.toString(), system.length < 1100)
        assertTrue(system.length <= LocalPrompt.MAX_SYSTEM_CHARS)
        val fitted = LocalPrompt.fit(base + "\n\n" + worst, emptyList(), "hola", emptyList())
        assertTrue(fitted.system.length < LocalPrompt.MAX_INPUT_CHARS / 2)
    }

    @Test
    fun `stripFrom removes the block for other providers`() {
        val prompt = base + "\n\n" + QwenGuide.forState(fresh)
        assertEquals(base.trim(), QwenGuide.stripFrom(prompt))
        assertEquals(base, QwenGuide.stripFrom(base))
    }
}
