package com.dremarc.zafiro.data.connections

import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

/** Una herramienta que anunció el servidor. */
data class RemoteTool(val name: String, val description: String = "", val readOnly: Boolean? = null)

sealed interface McpListResult {
    data class Tools(val tools: List<RemoteTool>) : McpListResult

    /** El servidor pide iniciar sesión. [resourceMetadata] sale de la cabecera `WWW-Authenticate`. */
    data class NeedsSignIn(val resourceMetadata: String?) : McpListResult

    data class Failed(val message: String) : McpListResult
}

/**
 * Cliente MCP mínimo por HTTP ("Streamable HTTP"): solo `initialize` y `tools/list`, para mostrar
 * en la pantalla Conexiones qué herramientas tiene un servidor. Las llamadas a herramientas no pasan
 * por aquí: las hace la API de Claude con el conector MCP.
 */
class RemoteMcpClient(client: OkHttpClient) {

    private val http = client.bounded(seconds = 30)

    suspend fun listTools(url: String, token: String?): McpListResult = withContext(Dispatchers.IO) {
        try {
            val init = post(url, token, null, rpc(1, "initialize", initializeParams()), waitFor = 1)
            if (init.code == 401) return@withContext McpListResult.NeedsSignIn(init.resourceMetadata)
            if (init.code !in 200..299) return@withContext McpListResult.Failed("HTTP ${init.code}")
            val session = init.sessionId
            init.message(1) ?: return@withContext McpListResult.Failed(tr("El servidor no respondió como MCP."))

            post(url, token, session, notification("notifications/initialized"))

            val tools = mutableListOf<RemoteTool>()
            var cursor: String? = null
            var id = 2
            do {
                val params = buildJsonObject { cursor?.let { put("cursor", it) } }
                val page = post(url, token, session, rpc(id, "tools/list", params), waitFor = id)
                if (page.code == 401) return@withContext McpListResult.NeedsSignIn(page.resourceMetadata)
                if (page.code !in 200..299) return@withContext McpListResult.Failed("HTTP ${page.code}")
                val message = page.message(id) ?: return@withContext McpListResult.Failed(tr("Respuesta vacía."))
                (message["error"] as? JsonObject)?.let { error ->
                    return@withContext McpListResult.Failed(error.str("message")?.let { oneLine(it, 160) } ?: tr("Error del servidor."))
                }
                val result = message["result"] as? JsonObject
                tools += parseTools(result)
                cursor = result?.str("nextCursor")
                id++
            } while (cursor != null && id < MAX_PAGES + 2 && tools.size < MAX_TOOLS)
            McpListResult.Tools(tools.distinctBy { it.name }.take(MAX_TOOLS))
        } catch (e: TooLargeException) {
            McpListResult.Failed(e.message.orEmpty())
        } catch (e: IOException) {
            McpListResult.Failed(tr("Sin conexión con el servidor."))
        } catch (e: IllegalArgumentException) {
            // OkHttp rechaza así una dirección mal escrita o una clave con caracteres no válidos.
            McpListResult.Failed(tr("La dirección o la clave tienen caracteres no válidos."))
        }
    }

    private class Reply(val code: Int, val sessionId: String?, val resourceMetadata: String?, val messages: List<JsonObject>) {
        fun message(id: Int): JsonObject? = messages.firstOrNull { (it["id"] as? JsonPrimitive)?.contentOrNull == id.toString() }
    }

    private fun post(url: String, token: String?, session: String?, body: JsonObject, waitFor: Int? = null): Reply {
        val request = Request.Builder()
            .url(url.trim())
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", PROTOCOL_VERSION)
            .apply {
                if (!token.isNullOrBlank()) header("Authorization", "Bearer ${token.trim()}")
                if (session != null) header("Mcp-Session-Id", session)
            }
            .post(body.toString().toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response -> return response.toReply(waitFor) }
    }

    private fun Response.toReply(waitFor: Int?): Reply {
        val metadata = header("WWW-Authenticate")?.let(::resourceMetadataFrom)
        val session = header("Mcp-Session-Id")
        if (!isSuccessful) return Reply(code, session, metadata, emptyList())
        val type = header("Content-Type").orEmpty()
        val messages = when {
            waitFor == null -> emptyList()
            type.startsWith("text/event-stream") -> readEvents(waitFor)
            else -> parseJson(limitedText())
        }
        return Reply(code, session, metadata, messages)
    }

    /** Lee eventos hasta la respuesta esperada: el servidor puede dejar el canal abierto después. */
    private fun Response.readEvents(waitFor: Int): List<JsonObject> {
        val source = limitedSource()
        val out = mutableListOf<JsonObject>()
        val event = StringBuilder()
        while (true) {
            val line = source.readUtf8Line()
            if (!line.isNullOrBlank()) {
                event.appendLine(line)
                continue
            }
            val messages = parseSse(event.toString())
            event.setLength(0)
            out += messages
            if (line == null || messages.any { it.str("id") == waitFor.toString() }) return out
        }
    }

    companion object {
        const val PROTOCOL_VERSION = "2025-06-18"
        private const val MAX_PAGES = 5
        /** Más herramientas no caben en una petición razonable ni en la pantalla. */
        const val MAX_TOOLS = 128
        private val JSON = "application/json".toMediaType()

        internal fun rpc(id: Int, method: String, params: JsonObject): JsonObject = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }

        private fun notification(method: String): JsonObject = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
        }

        private fun initializeParams(): JsonObject = buildJsonObject {
            put("protocolVersion", PROTOCOL_VERSION)
            putJsonObject("capabilities") {}
            putJsonObject("clientInfo") {
                put("name", "Zafiro")
                put("version", "1")
            }
        }

        /** Lee `resource_metadata="..."` de una cabecera `WWW-Authenticate: Bearer ...`. */
        internal fun resourceMetadataFrom(header: String): String? =
            Regex("resource_metadata=\"([^\"]+)\"").find(header)?.groupValues?.get(1)
                ?.takeIf { it.startsWith("https://") }

        /** Mensajes JSON-RPC dentro de un cuerpo `text/event-stream`. */
        internal fun parseSse(text: String): List<JsonObject> {
            val out = mutableListOf<JsonObject>()
            val data = StringBuilder()
            fun flush() {
                if (data.isNotEmpty()) out += parseJson(data.toString())
                data.setLength(0)
            }
            for (line in text.lineSequence()) {
                when {
                    line.isBlank() -> flush()
                    line.startsWith("data:") -> {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.substringAfter(':').trimStart())
                    }
                }
            }
            flush()
            return out
        }

        internal fun parseJson(text: String): List<JsonObject> {
            val element: JsonElement = runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: return emptyList()
            return when (element) {
                is JsonObject -> listOf(element)
                is JsonArray -> element.filterIsInstance<JsonObject>()
                else -> emptyList()
            }
        }

        internal fun parseTools(result: JsonObject?): List<RemoteTool> =
            (result?.get("tools") as? JsonArray).orEmpty().mapNotNull { item ->
                val tool = item as? JsonObject ?: return@mapNotNull null
                val name = tool.str("name") ?: return@mapNotNull null
                val hints = tool["annotations"] as? JsonObject
                fun hint(key: String) = (hints?.get(key) as? JsonPrimitive)?.booleanOrNull
                val readOnly = if (hint("destructiveHint") == true && hint("readOnlyHint") != true) false else hint("readOnlyHint")
                RemoteTool(name, oneLine(tool.str("description").orEmpty(), 300), readOnly)
            }

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    }
}
