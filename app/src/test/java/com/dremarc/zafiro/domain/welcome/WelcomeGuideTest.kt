package com.dremarc.zafiro.domain.welcome

import com.dremarc.zafiro.data.localai.LocalPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeGuideTest {
    private val fresh = WelcomeState(active = true)

    @Test
    fun `sin lista visible no se añade nada al prompt`() {
        assertEquals("", WelcomeGuide.rule(WelcomeState(active = false)))
        val finished = WelcomeTask.entries.fold(fresh) { state, task -> state.complete(task) }
        assertEquals("", WelcomeGuide.rule(finished))
    }

    @Test
    fun `la guia nombra solo las tareas que faltan`() {
        val rule = WelcomeGuide.rule(fresh.complete(WelcomeTask.TALK))
        assertTrue(rule.contains(WelcomeTexts.RADAR_TITLE))
        assertFalse(rule.contains(WelcomeTexts.TALK_TITLE))
    }

    @Test
    fun `la guia es corta para que quepa en Qwen local`() {
        assertTrue(WelcomeGuide.rule(fresh).length < 500)
    }

    @Test
    fun `el chat local conserva la guia y no la confunde con datos del telefono`() {
        val prompt = "Base\n\n" + WelcomeGuide.rule(fresh)
        val system = LocalPrompt.system(prompt)
        assertTrue(system.contains(WelcomeGuide.OPEN))
        assertTrue(system.contains(WelcomeTexts.TALK_TITLE))
    }
}
