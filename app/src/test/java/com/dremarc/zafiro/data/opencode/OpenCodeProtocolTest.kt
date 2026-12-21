package com.dremarc.zafiro.data.opencode

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenCodeProtocolTest {

    private val settings = AppSettings(
        freeAi = mapOf(
            FreeProvider.GEMINI to FreeProviderSettings(apiKeys = listOf(" ", "gk1", "gk2")),
            FreeProvider.GROK to FreeProviderSettings(apiKeys = listOf("xk"), model = "grok-x"),
        ),
    )

    @Test
    fun modelUsesFirstProviderWithKey() {
        assertEquals("google/${FreeProvider.GEMINI.defaultModel}", openCodeModel(settings))
        assertNull(openCodeModel(AppSettings()))
    }

    @Test
    fun localIsNotOfferedToOpenCode() {
        val localOnly = AppSettings(freeAi = mapOf(FreeProvider.LOCAL to FreeProviderSettings(apiKeys = listOf("k"))))
        assertNull(openCodeModel(localOnly))
    }

    @Test
    fun envHasFirstActiveKeyPerProviderAndDeniesTools() {
        val env = openCodeEnv(settings)
        assertEquals("gk1", env["GEMINI_API_KEY"])
        assertEquals("gk1", env["GOOGLE_GENERATIVE_AI_API_KEY"])
        assertEquals("xk", env["XAI_API_KEY"])
        assertFalse(env.containsKey("GROQ_API_KEY"))
        assertTrue(env.getValue("OPENCODE_CONFIG_CONTENT").contains("\"bash\":\"deny\""))
    }

    @Test
    fun keysNeverAppearInArguments() {
        val args = openCodeArgs(openCodeModel(settings)!!, openCodePrompt(settings, emptyList(), "hola", emptyList()))
        assertEquals(listOf("opencode", "run", "--format", "json", "--model"), args.take(5))
        assertTrue(args.none { it.contains("gk1") || it.contains("xk") })
    }

    @Test
    fun parsesTextAndErrorLines() {
        assertEquals(
            OpenCodeLine.Text("hola"),
            parseOpenCodeLine("""{"type":"text","sessionID":"s","part":{"type":"text","text":"hola"}}"""),
        )
        assertEquals(
            OpenCodeLine.Error("clave mala"),
            parseOpenCodeLine("""{"type":"error","error":{"name":"APIError","data":{"message":"clave mala"}}}"""),
        )
        assertEquals(OpenCodeLine.Ignored, parseOpenCodeLine("""{"type":"step_start","sessionID":"s"}"""))
        assertEquals(OpenCodeLine.Ignored, parseOpenCodeLine("ruido"))
    }
}
