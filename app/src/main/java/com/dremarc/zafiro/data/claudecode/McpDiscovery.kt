package com.dremarc.zafiro.data.claudecode

import com.dremarc.zafiro.data.extensions.isToolName
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Job
import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.data.extensions.mcpConfig
import com.dremarc.zafiro.data.extensions.mcpSecrets
import com.dremarc.zafiro.data.linux.ProotLinuxEnvironment
import com.dremarc.zafiro.data.linux.SetupState
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.IOException

private const val TIMEOUT_MS = 60_000L

/**
 * Pregunta a Claude Code qué herramientas ofrece un servidor: se lee el primer mensaje `init`
 * y se corta el proceso antes de que el modelo responda.
 */
class McpDiscovery(private val linux: ProotLinuxEnvironment) {

    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    suspend fun tools(server: McpServer): Result<List<String>> = withContext(Dispatchers.IO) {
        if (linux.state.value != SetupState.Ready) {
            return@withContext Result.failure(IOException(tr("Instala Linux primero.")))
        }
        val args = listOf(
            "claude", "-p",
            "--input-format", "stream-json", "--output-format", "stream-json", "--verbose",
            "--model", "claude-haiku-5-5", "--no-session-persistence", "--permission-mode", "dontAsk",
            "--tools", "", "--setting-sources", "",
            "--strict-mcp-config", "--mcp-config", mcpConfig(listOf(server)),
        )
        try {
            val process = linux.guestProcess(args, secrets = mcpSecrets(listOf(server)))
                .redirectErrorStream(true).start()
            // Al salir de la pantalla hay que matar el proceso: la lectura bloquea el hilo.
            val cancelHandle = currentCoroutineContext()[Job]
                ?.invokeOnCompletion(onCancelling = true) { process.destroy() }
            try {
                coroutineScope {
                    val watchdog = launch {
                        delay(TIMEOUT_MS)
                        process.destroy()
                    }
                    process.outputStream.bufferedWriter().use { it.write(PROBE + "\n") }
                    val found = process.inputStream.bufferedReader().useLines { lines ->
                        lines.firstNotNullOfOrNull { parseInit(it, server.name) }
                    }
                    watchdog.cancel()
                    process.destroy()
                    found ?: Result.failure(IOException(tr("Claude Code no respondió. Revisa la sesión en Terminal.")))
                }
            } finally {
                cancelHandle?.dispose()
                process.destroy()
            }
        } catch (e: IOException) {
            Result.failure(IOException(tr("No se pudo iniciar Claude Code: {0}", e.message ?: "?"), e))
        }
    }

    private companion object {
        const val PROBE = """{"type":"user","message":{"role":"user","content":[{"type":"text","text":"ok"}]}}"""
    }
}

/** Resultado a partir de la línea `init`; null si la línea es otra cosa. */
internal fun parseInit(line: String, server: String): Result<List<String>>? {
    if (!line.startsWith("{")) return null
    val json = runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull() ?: return null
    fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    if (json.text("type") != "system" || json.text("subtype") != "init") return null
    val status = (json["mcp_servers"] as? JsonArray)?.filterIsInstance<JsonObject>()
        ?.firstOrNull { it.text("name") == server }?.text("status")
    val prefix = "mcp__${server}__"
    val tools = (json["tools"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        ?.filter { it.startsWith(prefix) }?.map { it.removePrefix(prefix) }?.filter(::isToolName).orEmpty()
    return if (status == "connected" && tools.isNotEmpty()) {
        Result.success(tools)
    } else {
        Result.failure(IOException(tr("No se pudo conectar (estado: {0}). Revisa la dirección y el token.", status ?: "?")))
    }
}
