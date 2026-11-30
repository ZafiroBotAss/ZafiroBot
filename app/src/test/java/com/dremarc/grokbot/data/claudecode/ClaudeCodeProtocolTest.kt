package com.dremarc.grokbot.data.claudecode

import com.dremarc.grokbot.domain.model.AppError
import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.model.ChatException
import com.dremarc.grokbot.domain.model.ChatMessage
import com.dremarc.grokbot.domain.model.Role
import com.dremarc.grokbot.domain.model.StreamEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeCodeProtocolTest {

    private fun start() = """{"type":"stream_event","event":{"type":"message_start","message":{}}}"""

    private fun delta(text: String) =
        """{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"$text"}}}"""

    private fun text(events: List<StreamEvent>) =
        events.filterIsInstance<StreamEvent.TextDelta>().joinToString("") { it.text }

    @Test
    fun joinsTextAcrossTurnsAndFinishes() {
        val parser = ClaudeStreamParser()
        val events = listOf(
            "proot warning",
            start(), delta("Hola"),
            start(), delta("mundo"),
            """{"type":"result","is_error":false,"result":"mundo"}""",
        ).flatMap { parser.parse(it) }
        assertEquals("Hola\n\nmundo", text(events))
        assertTrue(parser.finished)
    }

    @Test
    fun readsWebSearchLinks() {
        val line = """{"type":"user","message":{"content":[{"type":"tool_result",""" +
            """"content":"Resultados\nLinks: [{\"title\":\"A\",\"url\":\"https://a.pe\"}]\n"}]}}"""
        val sources = ClaudeStreamParser().parse(line).filterIsInstance<StreamEvent.Sources>().single()
        assertEquals("https://a.pe", sources.sources.single().url)
    }

    @Test
    fun mapsLoginError() {
        val error = runCatching {
            ClaudeStreamParser().parse("""{"type":"result","is_error":true,"result":"Not logged in · Please run /login"}""")
        }.exceptionOrNull() as ChatException
        assertEquals(AppError.ClaudeLogin, error.error)
    }

    @Test
    fun onlyEnablesWebSearchTool() {
        val off = claudeArgs(AppSettings(webSearchEnabled = false), "hoy")
        assertEquals("", off[off.indexOf("--tools") + 1])
        assertFalse("--allowedTools" in off)
        val on = claudeArgs(AppSettings(webSearchEnabled = true), "hoy")
        assertEquals("WebSearch", on[on.indexOf("--allowedTools") + 1])
    }

    @Test
    fun inputCarriesHistoryAndCurrentText() {
        val history = listOf(ChatMessage(1, "c", Role.USER, "antes", 0))
        val input = claudeInput(AppSettings(), history, "ahora", emptyList())
        assertTrue("Usuario: antes" in input && "ahora" in input)
        assertFalse('\n' in input)
    }

    @Test
    fun googleModeIsReadOnlyAndWithoutWeb() {
        val args = claudeArgs(AppSettings(googleEnabled = true, webSearchEnabled = true), "hoy")
        val allowed = args[args.indexOf("--allowedTools") + 1].split(",")
        val blocked = args[args.indexOf("--disallowedTools") + 1].split(",")
        assertEquals("ToolSearch", args[args.indexOf("--tools") + 1])
        assertEquals("dontAsk", args[args.indexOf("--permission-mode") + 1])
        assertFalse("WebSearch" in allowed)
        assertFalse(allowed.any { it in blocked })
        assertFalse(allowed.any { Regex("send|create|delete|trash|update|share|reply|forward").containsMatchIn(it) })
        assertTrue("mcp__claude_ai_Gmail__send_message" in blocked)
    }
}
