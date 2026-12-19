package com.dremarc.zafiro.domain.chat

import com.dremarc.zafiro.data.remote.StreamDecoder
import com.dremarc.zafiro.domain.model.ActivityKind
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.model.TokenUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamActivityTest {

    private var now = 0L
    private val activity = StreamActivity({ now })

    @Test
    fun startsThinkingWithoutTokens() {
        val s = activity.snapshot()
        assertEquals(ActivityPhase.THINKING, s.phase)
        assertEquals(0L, s.tokens)
        assertEquals("Pensando… 0 s", s.statusText())
    }

    @Test
    fun followsReasoningToolSearchAndText() {
        activity.onEvent(StreamEvent.Activity(ActivityKind.REASONING, chars = 256))
        assertEquals(ActivityPhase.REASONING, activity.snapshot().phase)
        activity.onEvent(StreamEvent.Activity(ActivityKind.SEARCH))
        assertEquals(ActivityPhase.SEARCHING, activity.snapshot().phase)
        activity.onEvent(StreamEvent.Activity(ActivityKind.TOOL, "Skill"))
        assertEquals("Ejecutando Skill…", activity.snapshot().statusText().substringBefore(" 0 s"))
        activity.onEvent(StreamEvent.TextDelta("hola"))
        assertEquals(ActivityPhase.WRITING, activity.snapshot().phase)
        assertEquals(null, activity.snapshot().detail)
    }

    @Test
    fun blankTextDoesNotChangePhase() {
        activity.onEvent(StreamEvent.Activity(ActivityKind.REASONING))
        activity.onEvent(StreamEvent.TextDelta("\n\n"))
        assertEquals(ActivityPhase.REASONING, activity.snapshot().phase)
    }

    @Test
    fun estimatesTokensFromCharsAndMarksThem() {
        activity.onEvent(StreamEvent.Activity(ActivityKind.REASONING, chars = 200))
        activity.onEvent(StreamEvent.TextDelta("x".repeat(56)))
        now = 12_900
        val s = activity.snapshot()
        assertEquals(64L, s.tokens)
        assertTrue(s.estimated)
        assertEquals(12, s.seconds)
        assertEquals("Escribiendo… 12 s · ~64 tokens", s.statusText())
    }

    @Test
    fun reportedUsageWinsOverEstimate() {
        activity.onEvent(StreamEvent.TextDelta("x".repeat(400)))
        activity.onEvent(StreamEvent.Usage(TokenUsage(source = "Claude", model = "m", input = 10, output = 70)))
        val s = activity.snapshot()
        assertEquals(70L, s.tokens)
        assertFalse(s.estimated)
        assertEquals("Escribiendo… 0 s · 70 tokens", s.statusText())
    }

    @Test
    fun remembersEngine() {
        activity.onEvent(StreamEvent.Engine("Groq"))
        assertEquals("Groq", activity.snapshot().engine)
    }

    @Test
    fun decoderEmitsActivityFromBlocks() {
        val decoder = StreamDecoder()
        fun start(block: String) = decoder.decode(
            "content_block_start", """{"type":"content_block_start","content_block":$block}""",
        )
        assertEquals(listOf(StreamEvent.Activity(ActivityKind.REASONING)), start("""{"type":"thinking"}"""))
        assertEquals(
            listOf(StreamEvent.Activity(ActivityKind.SEARCH)),
            start("""{"type":"server_tool_use","name":"web_search"}"""),
        )
        assertEquals(
            listOf(StreamEvent.Activity(ActivityKind.TOOL, "read_file")),
            start("""{"type":"tool_use","name":"mcp__srv__read_file","input":{"token":"secret"}}"""),
        )
        assertEquals(
            listOf(StreamEvent.Activity(ActivityKind.REASONING, chars = 5)),
            decoder.decode(
                "content_block_delta",
                """{"type":"content_block_delta","delta":{"type":"thinking_delta","thinking":"abcde"}}""",
            ),
        )
    }
}
