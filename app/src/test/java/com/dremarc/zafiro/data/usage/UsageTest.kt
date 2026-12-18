package com.dremarc.zafiro.data.usage

import com.dremarc.zafiro.data.claudecode.ClaudeStreamParser
import com.dremarc.zafiro.data.freeai.parseOpenAiUsage
import com.dremarc.zafiro.data.remote.AnthropicUsage
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.PlanLimit
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.routing.ChatRoute
import com.dremarc.zafiro.domain.routing.ChatRouter
import com.dremarc.zafiro.ui.usage.formatTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneOffset
import java.util.Locale

class UsageTest {

    /** Formato tomado de una ejecución real de Claude Code 2.1.332. */
    @Test
    fun readsClaudeCodeUsageAndLimits() {
        val parser = ClaudeStreamParser()
        parser.parse(
            """{"type":"stream_event","event":{"type":"message_start","message":{"model":"claude-haiku-5-5"}}}""",
        )
        val limits = parser.parse(
            """{"type":"rate_limit_event","rate_limit_info":{"status":"allowed","resetsAt":100,"rateLimitType":"five_hour","unifiedWindows":{"five_hour":{"utilization":0.09,"resetsAt":100},"seven_day":{"utilization":0.42,"resetsAt":200}}}}""",
        )
        assertEquals(
            listOf(PlanLimit("five_hour", 0.09, 100), PlanLimit("seven_day", 0.42, 200)),
            (limits.single() as StreamEvent.Limits).limits,
        )
        val usage = parser.parse(
            """{"type":"result","is_error":false,"total_cost_usd":0.0001555,"usage":{"input_tokens":2,"cache_creation_input_tokens":764,"cache_read_input_tokens":0,"output_tokens":5}}""",
        ).single() as StreamEvent.Usage
        assertEquals("claude-haiku-5-5", usage.usage.model)
        assertEquals(771, usage.usage.total)
        assertEquals(0.0001555, usage.usage.costUsd!!, 1e-9)
    }

    @Test
    fun readsLimitsWithoutUnifiedWindows() {
        val event = ClaudeStreamParser().parse(
            """{"type":"rate_limit_event","rate_limit_info":{"resetsAt":100,"rateLimitType":"five_hour"}}""",
        ).single() as StreamEvent.Limits
        assertEquals(listOf(PlanLimit("five_hour", null, 100)), event.limits)
    }

    @Test
    fun joinsAnthropicApiUsageFromBothEvents() {
        val usage = AnthropicUsage()
        assertNull(usage.result())
        usage.feed("""{"type":"message_start","message":{"model":"claude-opus-5-5","usage":{"input_tokens":10,"cache_read_input_tokens":3,"output_tokens":1}}}""")
        usage.feed("""{"type":"message_delta","usage":{"output_tokens":40}}""")
        val result = usage.result()!!
        assertEquals(listOf(10L, 40L, 3L), listOf(result.input, result.output, result.cacheRead))
    }

    @Test
    fun readsOpenAiUsageAndSubtractsCache() {
        assertNull(parseOpenAiUsage("""{"choices":[{"delta":{"content":"a"}}],"usage":null}"""))
        assertEquals(
            Triple(80L, 7L, 20L),
            parseOpenAiUsage("""{"choices":[],"usage":{"prompt_tokens":100,"completion_tokens":7,"prompt_tokens_details":{"cached_tokens":20}}}"""),
        )
    }

    @Test
    fun sumsByDayAndModelAndKeepsOtherLimitWindows() {
        val day = 86_400_000L
        val records = listOf(
            UsageRecord(at = 10 * day + 5, source = "Claude", model = "a", input = 1, output = 2),
            UsageRecord(at = 4 * day + 5, source = "Claude", model = "b", input = 10, output = 20, cacheRead = 5),
            UsageRecord(at = 3 * day, source = "Claude", model = "b", input = 100, output = 0),
        )
        val now = 10 * day + 100
        assertEquals(3, totals(lastDays(records, 1, now, ZoneOffset.UTC)).total)
        assertEquals(38, totals(lastDays(records, 7, now, ZoneOffset.UTC)).total)
        assertEquals(listOf("b", "a"), byModel(records).map { it.first })

        val data = UsageData().withLimits(listOf(PlanLimit("five_hour", 0.1, 1), PlanLimit("seven_day", 0.2, 2)), 1)
            .withLimits(listOf(PlanLimit("five_hour", 0.5, 3)), 2)
        assertEquals(listOf(0.5, 0.2), data.limits.map { it.utilization })
    }

    @Test
    fun pinnedEngineNeverFallsBackSilentlyButGoogleStaysWithClaude() {
        val keys = mapOf(
            FreeProvider.GROQ to FreeProviderSettings(apiKeys = listOf("g")),
            FreeProvider.GROK to FreeProviderSettings(apiKeys = listOf("x")),
        )
        val pinned = AppSettings(freeAi = keys, engine = "GROK")
        assertEquals(ChatRoute.Free(listOf(FreeProvider.GROK), strict = true), ChatRouter.route(pinned, emptyList(), emptyList()))
        assertEquals(ChatRoute.Claude, ChatRouter.route(pinned.copy(googleEnabled = true), emptyList(), emptyList()))
        val claude = pinned.copy(freeAiEnabled = true, engine = AppSettings.ENGINE_CLAUDE)
        assertEquals(ChatRoute.Claude, ChatRouter.route(claude, emptyList(), emptyList()))
    }

    @Test
    fun formatsTokens() {
        assertEquals("950", formatTokens(950, Locale.US))
        assertEquals("1.2 k", formatTokens(1_234, Locale.US))
        assertEquals("3.4 M", formatTokens(3_400_000, Locale.US))
    }
}
