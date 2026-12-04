package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.model.freeSettingsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import com.dremarc.zafiro.domain.model.TokenUsage

/** Un proveedor gratis que responde con texto en streaming. */
interface FreeProviderStream {
    fun stream(
        provider: FreeProvider,
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent>
}

/**
 * Cliente único (OkHttp + SSE) para los proveedores compatibles con OpenAI.
 * Falla con ChatException; el enrutador decide si pasa al siguiente. Nunca registra la clave.
 */
class OpenAiCompatibleClient(
    private val client: OkHttpClient,
) : FreeProviderStream {

    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    override fun stream(
        provider: FreeProvider,
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> = flow {
        val providerSettings = settings.freeSettingsFor(provider)
        if (providerSettings.apiKey.isBlank()) throw ChatException(AppError.MissingApiKey)

        fun call(includeUsage: Boolean) = client.newCall(
            Request.Builder()
                .url(provider.baseUrl + "/chat/completions")
                .header("Authorization", "Bearer ${providerSettings.apiKey.trim()}")
                .header("accept", "text/event-stream")
                .post(
                    OpenAiRequestBuilder.build(
                        model = providerSettings.model,
                        systemPrompt = settings.systemPrompt,
                        history = history,
                        userText = userText,
                        attachments = attachments,
                        includeUsage = includeUsage,
                        thinking = provider == FreeProvider.NVIDIA && providerSettings.model == provider.defaultModel,
                    ).toString().toRequestBody(JSON_MEDIA_TYPE),
                )
                .build(),
        )

        var active = call(includeUsage = true)
        // Si el colector se cancela (botón Parar), se aborta la llamada HTTP.
        val cancelHandle = currentCoroutineContext()[Job]
            ?.invokeOnCompletion(onCancelling = true) { active.cancel() }
        try {
            val response = try {
                val first = active.execute()
                // Algún proveedor puede rechazar stream_options: se repite sin pedir el consumo.
                if (first.code != 400) {
                    first
                } else {
                    first.close()
                    active = call(includeUsage = false)
                    currentCoroutineContext().ensureActive()
                    active.execute()
                }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                throw ChatException(AppError.Network)
            }
            response.use { resp ->
                if (!resp.isSuccessful) throw ChatException(httpError(resp.code))
                val source = resp.body?.source()
                    ?: throw ChatException(AppError.Unknown("respuesta vacía"))
                val sse = SseEventParser()
                var usage: Triple<Long, Long, Long>? = null
                try {
                    var done = false
                    while (!done) {
                        val line = source.readUtf8Line()
                        val payload = if (line == null) sse.finish() else sse.feed(line)
                        if (payload != null) {
                            parseOpenAiUsage(payload)?.let { usage = it }
                            done = onPayload(payload)
                        }
                        if (line == null) break
                    }
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    throw ChatException(AppError.Network)
                }
                usage?.let { (input, output, cached) ->
                    emit(
                        StreamEvent.Usage(
                            TokenUsage(provider.label, providerSettings.model, input, output, cacheRead = cached),
                        ),
                    )
                }
            }
        } finally {
            cancelHandle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    /** Emite el texto del fragmento. Devuelve true al llegar [DONE]. */
    private suspend fun FlowCollector<StreamEvent>.onPayload(payload: String): Boolean =
        when (val chunk = OpenAiChunkParser.parse(payload)) {
            is OpenAiChunk.Text -> {
                emit(StreamEvent.TextDelta(chunk.text))
                false
            }
            is OpenAiChunk.Error -> throw ChatException(AppError.Server(chunk.message))
            OpenAiChunk.Done -> true
            OpenAiChunk.Empty -> false
        }

    private fun httpError(code: Int): AppError = when (code) {
        401, 403 -> AppError.InvalidApiKey
        429 -> AppError.RateLimited
        else -> AppError.Server("HTTP $code")
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

private val FreeProvider.baseUrl: String
    get() = when (this) {
        FreeProvider.GROQ -> "https://api.groq.com/openai/v1"
        FreeProvider.GEMINI -> "https://generativelanguage.googleapis.com/v1beta/openai"
        FreeProvider.NVIDIA -> "https://integrate.api.nvidia.com/v1"
        FreeProvider.OPENROUTER -> "https://openrouter.ai/api/v1"
        FreeProvider.GROK -> "https://api.x.ai/v1"
    }
