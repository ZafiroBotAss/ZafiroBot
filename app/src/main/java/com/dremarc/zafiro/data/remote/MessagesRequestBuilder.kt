package com.dremarc.zafiro.data.remote

import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Role
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Builds the JSON body of POST /v1/messages (Messages API, streaming enabled). */
internal object MessagesRequestBuilder {

    private const val MAX_TOKENS = 4096
    private const val WEB_SEARCH_MAX_USES = 5

    fun build(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
        connectors: List<McpServer> = emptyList(),
        extraSystem: String? = null,
    ): JsonObject = buildJsonObject {
        put("model", settings.model.ifBlank { AppSettings.DEFAULT_MODEL })
        put("max_tokens", MAX_TOKENS)
        put("stream", true)
        val system = listOfNotNull(settings.systemPrompt.takeIf { it.isNotBlank() }, extraSystem?.takeIf { it.isNotBlank() })
            .joinToString("\n\n")
        if (system.isNotBlank()) {
            put("system", system)
        }

        putJsonArray("messages") {
            for (message in history) {
                if (message.text.isBlank()) continue
                add(
                    buildJsonObject {
                        put("role", message.role.apiName())
                        put("content", message.text)
                    },
                )
            }
            // The current turn: attachments first, then the user's text.
            add(
                buildJsonObject {
                    put("role", "user")
                    put(
                        "content",
                        buildJsonArray {
                            attachments.forEach { add(it.toContentBlock()) }
                            add(
                                buildJsonObject {
                                    put("type", "text")
                                    put("text", userText.ifBlank { "Analiza los adjuntos." })
                                },
                            )
                        },
                    )
                },
            )
        }

        // Conector MCP de la API: Anthropic se conecta al servidor; solo van las herramientas elegidas.
        if (connectors.isNotEmpty()) {
            putJsonArray("mcp_servers") {
                connectors.forEach { server ->
                    add(
                        buildJsonObject {
                            put("type", "url")
                            put("url", server.url.trim())
                            put("name", server.name)
                            if (server.token.isNotBlank()) put("authorization_token", server.token.trim())
                        },
                    )
                }
            }
        }
        if (settings.webSearchEnabled || connectors.isNotEmpty()) {
            putJsonArray("tools") {
                if (settings.webSearchEnabled) {
                    add(
                        buildJsonObject {
                            put("type", "web_search_20250305")
                            put("name", "web_search")
                            put("max_uses", WEB_SEARCH_MAX_USES)
                        },
                    )
                }
                connectors.forEach { server ->
                    add(
                        buildJsonObject {
                            put("type", "mcp_toolset")
                            put("mcp_server_name", server.name)
                            putJsonObject("default_config") { put("enabled", false) }
                            putJsonObject("configs") {
                                server.allowed.forEach { tool -> putJsonObject(tool) { put("enabled", true) } }
                            }
                        },
                    )
                }
            }
        }
    }

    /** Cabecera beta del conector MCP de la API de mensajes. */
    const val MCP_BETA = "mcp-client-2025-11-20"

    private fun Role.apiName(): String = when (this) {
        Role.USER -> "user"
        Role.ASSISTANT -> "assistant"
    }

    private fun Attachment.toContentBlock(): JsonObject = when (this) {
        is Attachment.Image -> buildJsonObject {
            put("type", "image")
            putJsonObject("source") {
                put("type", "base64")
                put("media_type", mediaType)
                put("data", base64)
            }
        }
        is Attachment.Pdf -> buildJsonObject {
            put("type", "document")
            putJsonObject("source") {
                put("type", "base64")
                put("media_type", "application/pdf")
                put("data", base64)
            }
        }
        is Attachment.Text -> buildJsonObject {
            put("type", "text")
            put("text", "Contenido del archivo \"$name\":\n\n$content")
        }
    }
}
