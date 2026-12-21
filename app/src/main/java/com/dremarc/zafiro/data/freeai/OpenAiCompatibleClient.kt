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
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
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
 * Con varias claves por proveedor, pasa a la siguiente si la actual da 401, 402, 403 o 429.
 */
class OpenAiCompatibleClient(
    private val client: OkHttpClient,
    private val rotation: KeyRotation = KeyRotation(),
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
        val keys = rotation.order(provider, providerSettings.activeKeys)
        if (keys.isEmpty()) throw ChatException(AppError.MissingApiKey)

        fun call(key: String, includeUsage: Boolean) = client.newCall(
            Request.Builder()
                .url(provider.baseUrl + "/chat/completions")
                .header("Authorization", "Bearer $key")
                .header("accept", "text/event-stream")
                .post(
                    OpenAiRequestBuilder.build(
                        model = providerSettings.model,
                        systemPrompt = settings.systemPrompt,
                        history = history,
                        userText = userText,
                        attachments = attachments,
                        includeUsage = includeUsage,
                        reasoningEffort = if (includeUsage) provider.reasoningEffort else null,
                        thinking = provider == FreeProvider.NVIDIA && providerSettings.model == provider.defaultModel,
                    ).toString().toRequestBody(JSON_MEDIA_TYPE),
                )
                .build(),
        )

        var active: Call = call(keys.first(), includeUsage = true)
        // Si el colector se cancela (botón Parar), se aborta la llamada HTTP.
        val cancelHandle = currentCoroutineContext()[Job]
            ?.invokeOnCompletion(onCancelling = true) { active.cancel() }
        try {
            var chosen: Response? = null
            var chosenKey = keys.first()
            try {
                for ((index, key) in keys.withIndex()) {
                    active = call(key, includeUsage = true)
                    var current = active.execute()
                    // Algún proveedor puede rechazar stream_options: se repite sin pedir el consumo.
                    if (current.code == 400) {
                        current.close()
                        active = call(key, includeUsage = false)
                        currentCoroutineContext().ensureActive()
                        current = active.execute()
                    }
                    if (KeyRotation.shouldRotate(current.code) && index < keys.lastIndex) {
                        current.close()
                        currentCoroutineContext().ensureActive()
                        continue
                    }
                    chosen = current
                    chosenKey = key
                    break
                }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                throw ChatException(AppError.Network)
            }
            val response = chosen ?: throw ChatException(AppError.Unknown("respuesta vacía"))
            if (response.isSuccessful) rotation.markGood(provider, chosenKey)
            response.use { resp ->
                if (!resp.isSuccessful) {
                    val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw ChatException(
                        httpError(resp.code, OpenAiChunkParser.errorMessage(body)),
                        httpStatus = resp.code,
                        retryAfterSeconds = resp.header("retry-after")?.trim()?.toLongOrNull(),
                    )
                }
                val source = resp.body?.source()
                    ?: throw ChatException(AppError.Unknown("respuesta vacía"))
                val sse = SseEventParser()
                var usage: Triple<Long, Long, Long>? = null
                var hadText = false
                var finishReason: String? = null
                val stray = StringBuilder()
                try {
                    var done = false
                    while (!done) {
                        val line = source.readUtf8Line()
                        if (line != null && line.isNotBlank() && !line.startsWith("data:") && !line.startsWith(":") &&
                            stray.length < MAX_STRAY
                        ) {
                            stray.append(line)
                        }
                        val payload = if (line == null) sse.finish() else sse.feed(line)
                        if (payload != null) {
                            parseOpenAiUsage(payload)?.let { usage = it }
                            when (val chunk = OpenAiChunkParser.parse(payload)) {
                                is OpenAiChunk.Text -> {
                                    hadText = true
                                    emit(StreamEvent.TextDelta(chunk.text))
                                }
                                is OpenAiChunk.Finish -> finishReason = chunk.reason
                                is OpenAiChunk.Error -> throw ChatException(AppError.Server(chunk.message), httpStatus = 500)
                                OpenAiChunk.Done -> done = true
                                OpenAiChunk.Empty -> Unit
                            }
                        }
                        if (line == null) break
                    }
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    throw ChatException(AppError.Network)
                }
                if (!hadText) throw ChatException(AppError.Server(emptyReason(finishReason, stray.toString())))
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

    /** Motivo legible de una respuesta sin texto: error en cuerpo no SSE, motivo de fin o vacía. */
    private fun emptyReason(finishReason: String?, stray: String): String {
        OpenAiChunkParser.errorMessage(stray)?.let { return it }
        return when (finishReason?.lowercase()) {
            null -> "respuesta vacía"
            "length" -> "respuesta vacía (se agotó el límite de tokens, probablemente razonando)"
            "content_filter", "safety" -> "respuesta bloqueada por el filtro del proveedor"
            else -> "respuesta vacía (motivo: $finishReason)"
        }
    }

    private fun httpError(code: Int, detail: String?): AppError = when {
        code == 401 -> AppError.InvalidApiKey
        detail != null -> AppError.Server("HTTP $code: $detail")
        code == 429 -> AppError.RateLimited
        else -> AppError.Server("HTTP $code")
    }

    private companion object {
        const val MAX_STRAY = 1000
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

/** Gemini razona por defecto y eso retrasa el primer texto. La documentación oficial no confirma `low` para cada modelo: si responde 400, se repite sin reasoning_effort ni stream_options. */
private val FreeProvider.reasoningEffort: String?
    get() = if (this == FreeProvider.GEMINI) "low" else null

internal val FreeProvider.baseUrl: String
    get() = when (this) {
        FreeProvider.GROQ -> "https://api.groq.com/openai/v1"
        FreeProvider.GEMINI -> "https://generativelanguage.googleapis.com/v1beta/openai"
        FreeProvider.NVIDIA -> "https://integrate.api.nvidia.com/v1"
        FreeProvider.OPENROUTER -> "https://openrouter.ai/api/v1"
        FreeProvider.GROK -> "https://api.x.ai/v1"
        // llama-server en el propio teléfono (Terminal). Solo loopback: ver network_security_config.xml.
        FreeProvider.LOCAL -> "http://127.0.0.1:8080/v1"
    }
