package com.dremarc.zafiro.domain.routing

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.ClaudeModel
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.model.modelLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForcedClaudeReasonTest {
    private val nvidia = AppSettings(engine = "nvidia")
    private fun reason(s: AppSettings, h: List<ChatMessage> = emptyList(), a: List<Attachment> = emptyList()) =
        ChatRouter.forcedClaudeReason(s, h, a)

    private fun assistant(text: String) = ChatMessage(1L, "c", Role.ASSISTANT, text, 0L)

    @Test fun none() = assertNull(reason(nvidia))
    @Test fun google() = assertTrue(reason(nvidia.copy(googleEnabled = true))!!.contains("Mi Google"))
    @Test fun web() = assertTrue(reason(nvidia.copy(webSearchEnabled = true))!!.contains("búsqueda web"))
    @Test fun extensions() = assertTrue(reason(nvidia.copy(extensionsEnabled = true))!!.contains("Extensiones"))
    @Test fun image() = assertTrue(reason(nvidia, a = listOf(Attachment.Image("f.jpg", "image/jpeg", "AA")))!!.contains("imagen"))
    @Test fun pdf() = assertTrue(reason(nvidia, a = listOf(Attachment.Pdf("d.pdf", "AA")))!!.contains("PDF"))
    @Test fun privateHistory() =
        assertTrue(reason(nvidia, h = listOf(assistant(ResponseMarks.GOOGLE_HEADER + "hola")))!!.contains("datos privados"))

    @Test fun noneWhenClaudeOrAutoChosen() {
        assertNull(reason(AppSettings(engine = AppSettings.ENGINE_CLAUDE, googleEnabled = true)))
        assertNull(reason(AppSettings(googleEnabled = true)))
    }

    @Test fun reasonMatchesRouterForcing() {
        val s = nvidia.copy(webSearchEnabled = true)
        assertEquals(ChatRoute.Claude, ChatRouter.route(s, emptyList(), emptyList()))
        assertNotNull(reason(s))
    }

    @Test fun googleReadinessMessages() {
        assertNull(GoogleReadiness.problem(true, true))
        assertNull(GoogleReadiness.problem(true, null))
        assertTrue(GoogleReadiness.problem(false, null)!!.contains("Claude Code"))
        assertTrue(GoogleReadiness.problem(true, false)!!.contains("Google Drive"))
    }

    @Test fun modelListHasFourCurrentModelsWithDefaultIncluded() {
        assertEquals(
            listOf("claude-fable-5-2", "claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5"),
            ClaudeModel.values().map { it.id },
        )
        assertTrue(ClaudeModel.values().any { it.id == AppSettings.DEFAULT_MODEL })
        assertEquals("Fable 5.2", modelLabel("claude-fable-5-2"))
        assertTrue(ClaudeModel.values().all { it.hint.isNotBlank() })
    }
}
