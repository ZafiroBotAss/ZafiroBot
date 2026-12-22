package com.dremarc.zafiro.data.remote

import com.dremarc.zafiro.domain.model.ActivityKind
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.model.WebSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import com.dremarc.zafiro.domain.model.TokenUsage

/**
 * Turns Anthropic SSE events into domain [StreamEvent]s.
 *
 * Handled events:
 * - content_block_delta / text_delta      -> TextDelta
 * - content_block_start / web_search_tool_result -> Sources (search hits)
 * - content_block_delta / citations_delta -> Sources (cited pages)
 * - error                                 -> throws ChatException
 */
internal class StreamDecoder(private val withConnections: Boolean = false) {

    private val sources = LinkedHashMap<String, WebSource>()

    fun decode(eventName: String?, data: String): List<StreamEvent> {
        val json = runCatching { Json.parseToJsonElement(data).jsonObject }.getOrNull()
            ?: return emptyList()
        val type = eventName ?: json.str("type") ?: return emptyList()

        return when (type) {
            "content_block_start" -> {
                val block = json["content_block"] as? JsonObject ?: return emptyList()
                when (block.str("type")) {
                    "web_search_tool_result" -> addSearchResults(block["content"] as? JsonArray)
                    "thinking", "redacted_thinking" -> listOf(StreamEvent.Activity(ActivityKind.REASONING))
                    "tool_use", "server_tool_use", "mcp_tool_use" -> listOf(toolActivity(block.str("name")))
                    else -> emptyList()
                }
            }

            "content_block_delta" -> {
                val delta = json["delta"] as? JsonObject ?: return emptyList()
                when (delta.str("type")) {
                    "text_delta" -> listOf(StreamEvent.TextDelta(delta.str("text").orEmpty()))
                    "thinking_delta" -> listOf(StreamEvent.Activity(ActivityKind.REASONING, chars = delta.str("thinking").orEmpty().length))
                    "citations_delta" -> {
                        val citation = delta["citation"] as? JsonObject
                        val url = citation?.str("url")
                        if (citation != null && url != null && addSource(url, citation.str("title"))) {
                            listOf(StreamEvent.Sources(sources.values.toList()))
                        } else {
                            emptyList()
                        }
                    }
                    else -> emptyList()
                }
            }

            "error" -> {
                val error = json["error"] as? JsonObject
                val message = error?.str("message") ?: "error desconocido"
                throw ChatException(
                    when (error?.str("type")) {
                        "authentication_error", "permission_error" -> AppError.InvalidApiKey
                        "rate_limit_error" -> AppError.RateLimited
                        else -> connectionError(message).takeIf { withConnections } ?: AppError.Server(message)
                    },
                )
            }

            else -> emptyList()
        }
    }

    private fun toolActivity(name: String?): StreamEvent.Activity {
        val clean = name.orEmpty().substringAfterLast("__").filter { it.isLetterOrDigit() || it in "_-.:" }.take(40)
        return if (clean.contains("search", ignoreCase = true)) {
            StreamEvent.Activity(ActivityKind.SEARCH)
        } else {
            StreamEvent.Activity(ActivityKind.TOOL, clean.ifEmpty { null })
        }
    }

    private fun addSearchResults(results: JsonArray?): List<StreamEvent> {
        if (results == null) return emptyList()
        var changed = false
        for (item in results) {
            val obj = item as? JsonObject ?: continue
            val url = obj.str("url") ?: continue
            if (addSource(url, obj.str("title"))) changed = true
        }
        return if (changed) listOf(StreamEvent.Sources(sources.values.toList())) else emptyList()
    }

    /** Returns true when the URL was not seen before. */
    private fun addSource(url: String, title: String?): Boolean {
        if (sources.containsKey(url)) return false
        sources[url] = WebSource(title = title?.takeIf { it.isNotBlank() } ?: url, url = url)
        return true
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}

/** Une el consumo de `message_start` (entrada) y `message_delta` (salida final) de la API. */
internal class AnthropicUsage {
    private var usage: TokenUsage? = null

    fun feed(data: String) {
        val json = runCatching { Json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return
        val type = json.text("type")
        if (type == "message_start") {
            val message = json["message"] as? JsonObject ?: return
            val counts = message["usage"] as? JsonObject ?: return
            usage = TokenUsage(
                source = "Claude",
                model = message.text("model") ?: "claude",
                input = counts.count("input_tokens") ?: 0,
                output = counts.count("output_tokens") ?: 0,
                cacheRead = counts.count("cache_read_input_tokens") ?: 0,
                cacheWrite = counts.count("cache_creation_input_tokens") ?: 0,
            )
        } else if (type == "message_delta") {
            val counts = json["usage"] as? JsonObject ?: return
            usage = usage?.let { it.copy(output = counts.count("output_tokens") ?: it.output) }
        }
    }

    fun result(): TokenUsage? = usage

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.count(key: String): Long? = text(key)?.toLongOrNull()
}
