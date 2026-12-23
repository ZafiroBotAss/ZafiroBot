package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Role
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Une las líneas de un flujo SSE en eventos: un evento termina con una línea vacía. */
internal class SseEventParser {
    private val data = StringBuilder()
    private var hasData = false

    /** Devuelve el payload `data` cuando una línea vacía cierra el evento; si no, null. */
    fun feed(line: String): String? {
        if (line.isEmpty()) return flush()
        if (line.startsWith(":")) return null
        if (line.startsWith("data:")) {
            if (hasData) data.append('\n')
            data.append(line.substringAfter(':').removePrefix(" "))
            hasData = true
        }
        return null
    }

    /** Devuelve el evento pendiente al cerrarse el flujo. */
    fun finish(): String? = flush()

    private fun flush(): String? {
        if (!hasData) return null
        val payload = data.toString()
        data.setLength(0)
        hasData = false
        return payload
    }
}

/** Un fragmento del stream de chat/completions. */
internal sealed interface OpenAiChunk {
    data class Text(val text: String) : OpenAiChunk

    /** Marca [DONE]: fin del stream. */
    data object Done : OpenAiChunk

    /** Fragmento sin texto (rol, uso). */
    data object Empty : OpenAiChunk

    /** Fragmento sin texto que trae el motivo de fin (`stop`, `length`, `content_filter`...). */
    data class Finish(val reason: String) : OpenAiChunk

    data class Error(val message: String) : OpenAiChunk
}

internal object OpenAiChunkParser {
    private const val MAX_ERROR_LENGTH = 200

    fun parse(payload: String): OpenAiChunk {
        if (payload.trim() == "[DONE]") return OpenAiChunk.Done
        val parsed = runCatching { Json.parseToJsonElement(payload) }.getOrNull()
        // Gemini envuelve a veces el error en una lista: [{"error": {...}}].
        val root = (parsed as? JsonObject) ?: ((parsed as? JsonArray)?.firstOrNull() as? JsonObject)
            ?: return OpenAiChunk.Empty
        root["error"]?.let { error ->
            val message = (error as? JsonObject)?.str("message") ?: (error as? JsonPrimitive)?.contentOrNull
            return OpenAiChunk.Error(message.orEmpty().take(MAX_ERROR_LENGTH).ifBlank { "error del proveedor" })
        }
        val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
        val content = (choice?.get("delta") as? JsonObject)?.str("content")
        if (!content.isNullOrEmpty()) return OpenAiChunk.Text(content)
        val reason = choice?.str("finish_reason")
        return if (reason.isNullOrBlank()) OpenAiChunk.Empty else OpenAiChunk.Finish(reason)
    }

    /** Mensaje de un cuerpo de error (objeto o lista con `error.message`); null si no hay. Nunca incluye claves. */
    fun errorMessage(body: String): String? {
        val parsed = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return null
        val root = (parsed as? JsonObject) ?: ((parsed as? JsonArray)?.firstOrNull() as? JsonObject) ?: return null
        val error = root["error"]
        val message = (error as? JsonObject)?.str("message")
            ?: (error as? JsonPrimitive)?.contentOrNull
            ?: root.str("message")
        return message?.trim()?.take(MAX_ERROR_LENGTH)?.takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}

/** (entrada sin caché, salida, caché) del fragmento que traiga `usage`; null si no lo trae. */
internal fun parseOpenAiUsage(payload: String): Triple<Long, Long, Long>? {
    val root = runCatching { Json.parseToJsonElement(payload) as? JsonObject }.getOrNull() ?: return null
    val usage = root["usage"] as? JsonObject ?: return null
    fun JsonObject.count(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
    val prompt = usage.count("prompt_tokens") ?: return null
    val cached = (usage["prompt_tokens_details"] as? JsonObject)?.count("cached_tokens") ?: 0
    return Triple((prompt - cached).coerceAtLeast(0), usage.count("completion_tokens") ?: 0, cached)
}

/** Cuerpo de POST /chat/completions. Los adjuntos de imagen/PDF nunca llegan aquí (van a Claude). */
internal object OpenAiRequestBuilder {
    const val MAX_TOKENS = 4096

    fun build(
        model: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
        includeUsage: Boolean = true,
        /** Razonar antes de responder (Nemotron). El razonamiento llega aparte y no se muestra. */
        thinking: Boolean = false,
        /** Esfuerzo de razonamiento (`low`...): menos espera hasta el primer texto. null: no se envía. */
        reasoningEffort: String? = null,
        /** Envía el límite como `max_completion_tokens` en vez de `max_tokens`. */
        completionTokens: Boolean = false,
        maxTokens: Int = MAX_TOKENS,
        disableThinking: Boolean = false,
        browserSearch: Boolean = false,
    ): JsonObject = buildJsonObject {
        put("model", model)
        put("stream", true)
        if (includeUsage) putJsonObject("stream_options") { put("include_usage", true) }
        put(if (completionTokens) "max_completion_tokens" else "max_tokens", maxTokens)
        if (reasoningEffort != null) put("reasoning_effort", reasoningEffort)
        if (browserSearch) {
            putJsonArray("tools") { addJsonObject { put("type", "browser_search") } }
            put("tool_choice", "required")
        }
        if (disableThinking) {
            put("temperature", 0.1)
            putJsonObject("chat_template_kwargs") { put("enable_thinking", false) }
        }
        if (thinking) {
            // Valores del ejemplo de NVIDIA para este modelo.
            put("temperature", 1)
            put("top_p", 0.95)
            putJsonObject("chat_template_kwargs") { put("enable_thinking", true) }
        }
        putJsonArray("messages") {
            if (systemPrompt.isNotBlank()) add(message("system", systemPrompt))
            for (item in history) {
                if (item.text.isBlank()) continue
                add(message(if (item.role == Role.USER) "user" else "assistant", item.text))
            }
            add(message("user", currentTurnText(userText, attachments)))
        }
    }

    private fun message(role: String, content: String): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    private fun currentTurnText(userText: String, attachments: List<Attachment>): String {
        val files = attachments.filterIsInstance<Attachment.Text>()
            .joinToString("\n\n") { "Contenido del archivo \"${it.name}\":\n\n${it.content}" }
        val text = userText.ifBlank { "Analiza los adjuntos." }
        return if (files.isEmpty()) text else "$files\n\n$text"
    }
}
