package com.dremarc.zafiro.data.remote

import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.routing.ConnectionsUse
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

/**
 * Streams replies from https://api.anthropic.com/v1/messages using Server-Sent Events.
 * Cancelling the collector cancels the underlying OkHttp call (Stop button).
 */
class AnthropicAssistantRepository(
    private val client: OkHttpClient,
    /** Servidores MCP de la pantalla Conexiones, ya con el token al día. */
    private val connectors: suspend () -> List<McpServer> = { emptyList() },
    /** Contexto de solo lectura para este mensaje (por ejemplo, entregas de Canvas). */
    private val extraContext: suspend (userText: String) -> String? = { null },
) : AssistantRepository {

    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    override fun streamReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> = flow {
        if (settings.apiKey.isBlank()) throw ChatException(AppError.MissingApiKey)

        // Si una conexión falla al prepararse, el chat sigue sin ella.
        // Los datos de Google de este chat no se ponen al alcance de servidores de terceros.
        val servers = if (settings.connectionsEnabled && !ConnectionsUse.hasGoogleData(history)) {
            optional { connectors() }.orEmpty()
        } else {
            emptyList()
        }
        val context = if (settings.connectionsEnabled) optional { extraContext(userText) } else null
        val body = MessagesRequestBuilder.build(settings, history, userText, attachments, servers, context)
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-api-key", settings.apiKey.trim())
            .header("anthropic-version", API_VERSION)
            .header("accept", "text/event-stream")
            .apply { if (servers.isNotEmpty()) header("anthropic-beta", MessagesRequestBuilder.MCP_BETA) }
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        // Con datos de conexiones, la respuesta se marca para que nunca pase a otra IA.
        var marked = servers.isEmpty() && context == null

        val call = client.newCall(request)
        // If the collector is cancelled while we block on the socket, abort the HTTP call.
        val cancelHandle = currentCoroutineContext()[Job]
            ?.invokeOnCompletion(onCancelling = true) { call.cancel() }
        try {
            val response = try {
                call.execute()
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                throw ChatException(AppError.Network)
            }

            response.use { resp ->
                if (!resp.isSuccessful) {
                    throw ChatException(parseHttpError(resp, servers.isNotEmpty()))
                }
                val source = resp.body?.source()
                    ?: throw ChatException(AppError.Unknown("respuesta vacía"))
                val decoder = StreamDecoder(withConnections = servers.isNotEmpty())
                val usage = AnthropicUsage()
                var eventName: String? = null
                val data = StringBuilder()
                try {
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.isEmpty() -> {
                                // A blank line terminates one SSE event.
                                if (data.isNotEmpty()) {
                                    usage.feed(data.toString())
                                    for (event in decoder.decode(eventName, data.toString())) {
                                        if (!marked && event is StreamEvent.TextDelta) {
                                            marked = true
                                            emit(StreamEvent.TextDelta(ResponseMarks.CONNECTIONS_HEADER))
                                        }
                                        emit(event)
                                    }
                                }
                                eventName = null
                                data.setLength(0)
                            }
                            line.startsWith("event:") -> eventName = line.substringAfter(':').trim()
                            line.startsWith("data:") -> {
                                if (data.isNotEmpty()) data.append('\n')
                                data.append(line.substringAfter(':').trimStart())
                            }
                        }
                    }
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    throw ChatException(AppError.Network)
                }
                usage.result()?.let { emit(StreamEvent.Usage(it)) }
            }
        } finally {
            cancelHandle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun <T> optional(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun parseHttpError(response: Response, withConnections: Boolean): AppError {
        val detail = runCatching {
            val text = response.body?.string().orEmpty()
            Json.parseToJsonElement(text).jsonObject["error"]?.jsonObject
                ?.get("message")?.jsonPrimitive?.content
        }.getOrNull()

        if (withConnections) connectionError(detail)?.let { return it }
        return when (response.code) {
            401, 403 -> AppError.InvalidApiKey
            429 -> AppError.RateLimited
            else -> AppError.Server(detail ?: "HTTP ${response.code}")
        }
    }

    private companion object {
        const val ENDPOINT = "https://api.anthropic.com/v1/messages"
        const val API_VERSION = "2023-06-01"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

/** La API rechaza el mensaje entero si un servidor MCP falla: se dice qué hacer para seguir. */
internal fun connectionError(detail: String?): AppError? =
    if (detail == null || !detail.contains("mcp", ignoreCase = true)) null
    else AppError.Unavailable(
        tr("Una conexión falló y Claude no pudo responder. Apágala o inicia sesión otra vez en Conexiones. Detalle: {0}", detail.take(200)),
    )
