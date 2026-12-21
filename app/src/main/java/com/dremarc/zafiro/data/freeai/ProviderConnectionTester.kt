package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.ChatProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Resultado de probar una clave: [code] 0 si no hubo respuesta HTTP. Nunca contiene la clave. */
data class KeyCheck(
    val index: Int,
    val ok: Boolean,
    val code: Int,
    val message: String? = null,
    val models: List<String> = emptyList(),
)

/** Llama a GET /models del proveedor con cada clave guardada. */
class ProviderConnectionTester(private val client: OkHttpClient) {

    suspend fun test(provider: ChatProvider, keys: List<String>): List<KeyCheck> = withContext(Dispatchers.IO) {
        keys.mapIndexed { index, key -> check(provider, index, key) }
    }

    private fun check(provider: ChatProvider, index: Int, key: String): KeyCheck {
        return try {
            val request = Request.Builder()
                .url(provider.baseUrl + "/models")
                .header("Authorization", "Bearer $key")
                .get()
                .build()
            client.forProvider(provider).newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    KeyCheck(index, true, response.code, models = parseModelIds(body))
                } else {
                    KeyCheck(index, false, response.code, OpenAiChunkParser.errorMessage(body))
                }
            }
        } catch (e: IOException) {
            KeyCheck(index, false, 0, e.javaClass.simpleName)
        } catch (e: IllegalArgumentException) {
            KeyCheck(index, false, 0, e.javaClass.simpleName)
        }
    }

    companion object {
        /** Ids de `{"data":[{"id":...}]}`; Gemini antepone `models/`, que se quita. */
        fun parseModelIds(body: String): List<String> {
            val parsed = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
            val data = ((parsed as? JsonObject)?.get("data") ?: (parsed as? JsonObject)?.get("models")) as? JsonArray
                ?: (parsed as? JsonArray)
                ?: return emptyList()
            return data.mapNotNull { item ->
                val id = (item as? JsonObject)?.let { (it["id"] as? JsonPrimitive)?.contentOrNull ?: (it["name"] as? JsonPrimitive)?.contentOrNull }
                id?.removePrefix("models/")?.takeIf { it.isNotBlank() }
            }
        }

        /** Los ids de chat más útiles de Gemini primero: `gemini-*` sin imagen, audio, embeddings ni TTS. */
        fun suggestedGemini(ids: List<String>, limit: Int = 8): List<String> =
            ids.filter { it.startsWith("gemini-") && SKIP.none { s -> s in it } }.distinct().take(limit)

        private val SKIP = listOf("embedding", "image", "tts", "transcribe", "live", "decision", "omni", "audio")
    }
}
