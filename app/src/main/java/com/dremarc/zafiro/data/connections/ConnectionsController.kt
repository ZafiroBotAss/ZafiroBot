package com.dremarc.zafiro.data.connections

import com.dremarc.zafiro.data.extensions.ExtensionsRepository
import com.dremarc.zafiro.data.extensions.McpOAuth
import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.data.extensions.isExtensionName
import com.dremarc.zafiro.data.extensions.isServerUrl
import com.dremarc.zafiro.data.extensions.isToolName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Conexiones ya preparadas para escribir solo la clave: los servidores MCP oficiales de Google. */
enum class ConnectionPreset(val title: String, val serverName: String, val url: String, val scopes: String, val help: String) {
    GOOGLE_DRIVE(
        "Google Drive",
        "google-drive",
        "https://drivemcp.googleapis.com/mcp/v1",
        "https://www.googleapis.com/auth/drive.readonly",
        "Buscar y leer tus archivos de Drive (solo lectura).",
    ),
    GOOGLE_TASKS(
        "Google Tasks",
        "google-tasks",
        "https://tasksmcp.googleapis.com/mcp/v1",
        "https://www.googleapis.com/auth/tasks.readonly",
        "Ver tus listas y tareas de Google Tasks (solo lectura).",
    ),
}

/** Lo que la pantalla muestra mientras trabaja. */
data class ConnectionsUi(
    val busy: Set<String> = emptySet(),
    val message: String? = null,
    /** Descripciones de las herramientas que se vieron en esta sesión (nombre -> texto). */
    val descriptions: Map<String, Map<String, String>> = emptyMap(),
    /** Lo que el propio servidor dice de cada herramienta (readOnlyHint), si lo dice. */
    val readOnlyHints: Map<String, Map<String, Boolean>> = emptyMap(),
    val canvasBusy: Boolean = false,
)

/**
 * Lógica de la pantalla Conexiones. Los servidores MCP se guardan en el mismo almacén cifrado que
 * Extensiones (así también los ve Claude Code); Canvas va en su propio almacén.
 */
class ConnectionsController(
    private val extensions: ExtensionsRepository,
    private val canvasSettings: CanvasSettings,
    private val mcp: RemoteMcpClient,
    private val oauth: McpOAuthFlow,
    private val canvas: CanvasClient,
    private val scope: CoroutineScope,
) {
    private val state = MutableStateFlow(ConnectionsUi())
    val ui: StateFlow<ConnectionsUi> = state.asStateFlow()
    val servers get() = extensions.data
    val canvasConfig get() = canvasSettings.config

    private val refreshLock = Mutex()
    private var signInJob: Job? = null

    fun consumeMessage() = state.update { it.copy(message = null) }

    /** Añade un servidor por dirección. Devuelve un texto de error o null si se añadió. */
    fun addServer(rawName: String, rawUrl: String, token: String = "", base: McpOAuth? = null): String? {
        val url = rawUrl.trim()
        if (!isServerUrl(url) || !url.startsWith("https://")) return "La dirección debe empezar por https://"
        val name = slug(rawName.ifBlank { hostName(url) })
        if (!isExtensionName(name)) return "Usa un nombre corto con letras y números."
        if (extensions.data.value.servers.any { it.name == name }) return "Ya hay una conexión con ese nombre."
        extensions.update { data -> data.copy(servers = data.servers + McpServer(name = name, url = url, token = token.trim(), oauth = base)) }
        refreshTools(name)
        return null
    }

    fun addPreset(preset: ConnectionPreset, clientId: String, clientSecret: String): String? {
        if (clientId.isBlank()) return "Pega el Client ID de tu proyecto de Google Cloud."
        val base = McpOAuth(
            clientId = clientId.trim(),
            clientSecret = clientSecret.trim(),
            scopes = preset.scopes,
            issuer = "https://accounts.google.com",
            google = true,
        )
        return addServer(preset.serverName, preset.url, base = base)
    }

    fun remove(name: String) {
        extensions.update { data -> data.copy(servers = data.servers.filterNot { it.name == name }) }
    }

    fun setEnabled(name: String, enabled: Boolean) = edit(name) { it.copy(enabled = enabled) }

    fun setToolAllowed(name: String, tool: String, allowed: Boolean) = edit(name) { server ->
        if (tool !in server.tools || !isToolName(tool)) return@edit server
        server.copy(allowed = if (allowed) (server.allowed + tool).distinct() else server.allowed - tool)
    }

    /** Enciende solo las herramientas claramente de lectura; todo lo demás queda apagado. */
    fun allowReadOnly(name: String) = edit(name) { server ->
        val hints = state.value.readOnlyHints[name].orEmpty()
        server.copy(allowed = server.tools.filter { isToolName(it) && ToolSafety.isReadOnly(it, hints[it]) })
    }

    fun signOut(name: String) = edit(name) { server ->
        server.copy(token = "", oauth = server.oauth?.copy(refreshToken = "", expiresAt = 0))
    }

    /** Vuelve a pedir la lista de herramientas (también sirve para probar la conexión). */
    fun refreshTools(name: String) {
        val server = find(name) ?: return
        busy(name, true)
        scope.launch {
            try {
                val ready = runCatching { oauth.fresh(server) }.getOrDefault(server).also { if (it != server) save(it) }
                when (val result = mcp.listTools(ready.url, ready.token.ifBlank { null })) {
                    is McpListResult.Tools -> {
                        val names = result.tools.map { it.name }.filter(::isToolName)
                        edit(name) { it.copy(tools = names, allowed = it.allowed.filter(names::contains)) }
                        state.update { ui ->
                            ui.copy(
                                descriptions = ui.descriptions + (name to result.tools.associate { it.name to it.description }),
                                readOnlyHints = ui.readOnlyHints +
                                    (name to result.tools.mapNotNull { t -> t.readOnly?.let { t.name to it } }.toMap()),
                                message = if (names.isEmpty()) "El servidor no tiene herramientas." else null,
                            )
                        }
                    }
                    is McpListResult.NeedsSignIn -> {
                        // Desde ahora la conexión muestra el botón "Iniciar sesión".
                        edit(name) { it.copy(token = "", oauth = it.oauth ?: McpOAuth()) }
                        say("$name: falta iniciar sesión.")
                    }
                    is McpListResult.Failed -> say("$name: ${result.message}")
                }
            } finally {
                busy(name, false)
            }
        }
    }

    /**
     * Prepara el inicio de sesión y llama a [openBrowser] con la dirección. Espera la vuelta en
     * 127.0.0.1 y guarda el token cifrado.
     */
    fun signIn(name: String, openBrowser: (String) -> Unit) {
        val server = find(name) ?: return
        signInJob?.cancel()
        busy(name, true)
        signInJob = scope.launch {
            val receiver = try {
                LoopbackReceiver.open(server.oauth?.redirectUri)
            } catch (e: IOException) {
                say("No se pudo preparar el inicio de sesión.")
                busy(name, false)
                return@launch
            }
            try {
                val hint = (mcp.listTools(server.url, null) as? McpListResult.NeedsSignIn)?.resourceMetadata
                val prepared = oauth.prepare(server, server.oauth ?: McpOAuth(), hint, receiver.redirectUri)
                save(server.copy(oauth = prepared))
                val pending = oauth.start(prepared)
                openBrowser(pending.authorizationUrl)
                val callback = receiver.await(pending.state)
                val code = callback.code ?: throw OAuthException("No se completó: ${callback.error ?: "cancelado"}.")
                val (token, updated) = oauth.exchange(pending, code)
                edit(name) { it.copy(token = token, oauth = updated) }
                say("$name conectado. Elige qué herramientas puede usar Claude.")
                refreshTools(name)
            } catch (e: OAuthException) {
                say(e.message ?: "No se pudo iniciar sesión.")
            } catch (e: IOException) {
                say("Sin conexión con el servidor de inicio de sesión.")
            } finally {
                receiver.close()
                busy(name, false)
            }
        }
    }

    fun cancelSignIn() {
        signInJob?.cancel()
    }

    /** Servidores listos para la API de Claude, con el token refrescado si hacía falta. */
    suspend fun forApi(): List<McpServer> = refreshLock.withLock {
        extensions.data.value.servers.filter { it.usableByApi }.map { server ->
            val ready = runCatching { oauth.fresh(server) }.getOrDefault(server)
            if (ready != server) save(ready)
            ready
        }.filter { it.oauth == null || it.token.isNotBlank() }
    }

    // --- Canvas ---

    fun saveCanvas(baseUrl: String, token: String, enabled: Boolean) {
        val current = canvasSettings.config.value
        val changed = current.baseUrl != baseUrl.trim() || current.token != token.trim()
        canvasSettings.save(
            current.copy(baseUrl = baseUrl.trim(), token = token.trim(), enabled = enabled, userName = if (changed) "" else current.userName),
        )
        canvas.clearCache()
    }

    fun testCanvas() {
        val config = canvasSettings.config.value
        if (Canvas.normalizeUrl(config.baseUrl) == null) return say("Escribe la dirección de Canvas con https://")
        if (config.token.isBlank()) return say("Pega tu token de Canvas.")
        state.update { it.copy(canvasBusy = true) }
        scope.launch {
            canvas.whoAmI(config)
                .onSuccess { user ->
                    canvasSettings.save(canvasSettings.config.value.copy(userName = user))
                    say("Canvas conectado como $user.")
                }
                .onFailure { say(it.message ?: "No se pudo conectar con Canvas.") }
            state.update { it.copy(canvasBusy = false) }
        }
    }

    fun removeCanvas() {
        canvasSettings.save(CanvasConfig())
        canvas.clearCache()
    }

    /** Bloque de contexto de Canvas para este mensaje, o null si no toca. */
    suspend fun canvasContext(userText: String): String? {
        val config = canvasSettings.config.value
        if (!config.ready || !Canvas.isRelevant(userText)) return null
        return canvas.upcoming(config).getOrNull()?.let(Canvas::contextBlock)
    }

    // --- utilidades ---

    private fun find(name: String) = extensions.data.value.servers.firstOrNull { it.name == name }

    private fun save(server: McpServer) = edit(server.name) { current ->
        // Solo se copian token y OAuth: el usuario pudo cambiar herramientas mientras tanto.
        current.copy(token = server.token, oauth = server.oauth)
    }

    private fun edit(name: String, change: (McpServer) -> McpServer) {
        extensions.update { data -> data.copy(servers = data.servers.map { if (it.name == name) change(it) else it }) }
    }

    private fun busy(name: String, value: Boolean) =
        state.update { it.copy(busy = if (value) it.busy + name else it.busy - name) }

    private fun say(text: String) = state.update { it.copy(message = text) }

    companion object {
        internal fun slug(text: String): String =
            text.lowercase().map { if (it.isLetterOrDigit() && it.code < 128) it else '-' }.joinToString("")
                .replace(Regex("-+"), "-").trim('-').take(40)

        private fun hostName(url: String): String =
            runCatching { java.net.URI(url).host.substringBefore('.') }.getOrDefault("mcp")
    }
}

/** Avisos sobre herramientas que cambian cosas: la API las ejecuta sin preguntar en el teléfono. */
object ToolSafety {
    private val READ_VERBS = setOf("get", "list", "search", "read", "fetch", "find", "describe")
    private val WRITE_WORDS = setOf(
        "create", "update", "delete", "remove", "send", "write", "insert", "patch", "move", "trash", "share",
        "upload", "complete", "edit", "modify", "add", "set", "post", "reply", "forward", "copy", "rename",
        "execute", "exec", "run", "drop", "truncate", "destroy", "purge", "publish", "deploy", "merge", "push",
        "cancel", "approve", "reset", "clear", "mark", "archive", "revoke", "grant",
    )

    /**
     * Lista de permitidos: el nombre no puede llevar un verbo de escritura, diga lo que diga el servidor,
     * y debe empezar por uno de lectura o venir marcado como de solo lectura. «query» suele ejecutar SQL.
     */
    fun isReadOnly(tool: String, readOnlyHint: Boolean? = null): Boolean {
        if (readOnlyHint == false) return false
        val words = tool.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase().split('_', '-', '.')
            .filter { it.isNotEmpty() }
        if (words.any { it in WRITE_WORDS }) return false
        return readOnlyHint == true || words.firstOrNull() in READ_VERBS
    }

    fun looksLikeWrite(tool: String, readOnlyHint: Boolean? = null): Boolean = !isReadOnly(tool, readOnlyHint)
}
