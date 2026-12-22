package com.dremarc.zafiro.data.connections

import com.dremarc.zafiro.data.extensions.ExtensionsData
import com.dremarc.zafiro.data.extensions.ExtensionsRepository
import com.dremarc.zafiro.data.extensions.McpOAuth
import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.data.extensions.isExtensionName
import com.dremarc.zafiro.data.extensions.isServerUrl
import com.dremarc.zafiro.data.extensions.isToolName
import com.dremarc.zafiro.domain.routing.ActiveConnections
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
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
    /** Conexión que espera la vuelta del navegador; se puede cancelar. */
    val signingIn: String? = null,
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
    /** Aviso breve fuera de la pantalla Conexiones (por ejemplo, en el chat). */
    private val notify: (String) -> Unit = {},
) {
    private val state = MutableStateFlow(ConnectionsUi())
    val ui: StateFlow<ConnectionsUi> = state.asStateFlow()
    val servers get() = extensions.data
    val canvasConfig get() = canvasSettings.config

    fun active(): ActiveConnections =
        ActiveConnections(servers = extensions.data.value.servers.any { it.signedInForApi }, canvas = canvasSettings.config.value.ready)

    private val refreshLock = Mutex()
    private var signInJob: Job? = null

    fun consumeMessage() = state.update { it.copy(message = null) }

    /** Añade un servidor por dirección. Devuelve un texto de error o null si se añadió. */
    fun addServer(rawName: String, rawUrl: String, token: String = "", base: McpOAuth? = null): String? {
        val url = rawUrl.trim()
        if (!isServerUrl(url) || !url.startsWith("https://")) return tr("La dirección debe empezar por https://")
        val name = slug(rawName.ifBlank { hostName(url) })
        if (!isExtensionName(name)) return tr("Usa un nombre corto con letras y números.")
        if (extensions.data.value.servers.any { it.name == name }) return tr("Ya hay una conexión con ese nombre.")
        extensions.update { data -> data.copy(servers = data.servers + McpServer(name = name, url = url, token = token.trim(), oauth = base)) }
        refreshTools(name)
        return null
    }

    fun addPreset(preset: ConnectionPreset, clientId: String, clientSecret: String): String? {
        if (clientId.isBlank()) return tr("Pega el Client ID de tu proyecto de Google Cloud.")
        val base = McpOAuth(
            clientId = clientId.trim(),
            clientSecret = clientSecret.trim(),
            scopes = preset.scopes,
            issuer = "https://accounts.google.com",
            google = true,
        )
        return addServer(preset.serverName, preset.url, base = base)
    }

    /** Servidor propio; el Client ID solo hace falta si el servidor no registra a Zafiro por su cuenta. */
    fun addCustom(name: String, url: String, token: String, clientId: String, clientSecret: String): String? {
        if (clientId.isBlank() && clientSecret.isNotBlank()) return tr("Falta el Client ID.")
        val base = if (clientId.isBlank()) null else McpOAuth(clientId = clientId.trim(), clientSecret = clientSecret.trim())
        return addServer(name, url, token, base)
    }

    fun remove(name: String) {
        if (state.value.signingIn == name) cancelSignIn()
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
                val ready = if (server.token.isBlank()) server else when (val renewed = renew(name)) {
                    is Renewed.Ready -> renewed.server
                    Renewed.Expired -> return@launch say(tr("{0}: la sesión caducó. Vuelve a iniciar sesión.", name))
                    Renewed.Offline -> return@launch say(tr("{0}: no pude renovar la sesión. Revisa tu conexión e inténtalo otra vez.", name))
                    Renewed.Unavailable -> return@launch
                }
                when (val result = mcp.listTools(ready.url, ready.token.ifBlank { null })) {
                    is McpListResult.Tools -> {
                        val names = result.tools.map { it.name }.filter(::isToolName)
                        edit(name) { it.copy(tools = names, allowed = it.allowed.filter(names::contains)) }
                        state.update { ui ->
                            ui.copy(
                                descriptions = ui.descriptions + (name to result.tools.associate { it.name to it.description }),
                                readOnlyHints = ui.readOnlyHints +
                                    (name to result.tools.mapNotNull { t -> t.readOnly?.let { t.name to it } }.toMap()),
                                message = when {
                                    names.isEmpty() -> tr("El servidor no tiene herramientas.")
                                    names.size >= RemoteMcpClient.MAX_TOOLS ->
                                        tr("{0}: solo se muestran las primeras {1} herramientas.", name, RemoteMcpClient.MAX_TOOLS)
                                    else -> null
                                },
                            )
                        }
                    }
                    is McpListResult.NeedsSignIn -> {
                        // Un token pegado a mano no se puede recuperar: un solo rechazo no lo borra.
                        if (ready.token.isNotBlank() && ready.oauth?.tokenEndpoint.isNullOrBlank()) {
                            say(tr("{0}: el servidor no aceptó tu token. Si sigue igual, quita la conexión y agrégala con otro.", name))
                        } else {
                            // Desde ahora la conexión muestra el botón "Iniciar sesión".
                            edit(name) { if (it.token == ready.token) it.copy(token = "", oauth = it.oauth ?: McpOAuth()) else it }
                            say(tr("{0}: falta iniciar sesión.", name))
                        }
                    }
                    is McpListResult.Failed -> say("$name: ${result.message}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(tr("{0}: no se pudo conectar.", name))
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
        val previous = signInJob
        signInJob = scope.launch {
            previous?.cancelAndJoin()
            val server = find(name) ?: return@launch
            busy(name, true)
            state.update { it.copy(signingIn = name) }
            var receiver: LoopbackReceiver? = null
            try {
                receiver = LoopbackReceiver.open(server.oauth?.redirectUri)
                val hint = (mcp.listTools(server.url, null) as? McpListResult.NeedsSignIn)?.resourceMetadata
                val prepared = oauth.prepare(server, server.oauth ?: McpOAuth(), hint, receiver.redirectUri)
                edit(name) { it.copy(oauth = prepared) }
                val pending = oauth.start(prepared)
                openBrowser(pending.authorizationUrl)
                val callback = receiver.await(pending.state)
                val code = callback.code
                    ?: throw OAuthException(tr("No se completó: {0}.", oneLine(callback.error ?: tr("cancelado"), 160)))
                val (token, updated) = oauth.exchange(pending, code)
                edit(name) { it.copy(token = token, oauth = updated) }
                say(tr("{0} conectado. Elige qué herramientas puede usar Claude.", name))
                refreshTools(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OAuthException) {
                say(e.message ?: tr("No se pudo iniciar sesión."))
            } catch (e: IOException) {
                say(tr("Sin conexión con el servidor de inicio de sesión."))
            } catch (e: Exception) {
                // Direcciones o claves con caracteres raros: se avisa en vez de cerrar la app.
                say(tr("No se pudo iniciar sesión."))
            } finally {
                receiver?.close()
                state.update { it.copy(signingIn = null) }
                busy(name, false)
            }
        }
    }

    fun cancelSignIn() {
        signInJob?.cancel()
    }

    /** No hay navegador que abra la página de inicio de sesión. */
    fun noBrowser() {
        cancelSignIn()
        say(tr("No hay un navegador para iniciar sesión."))
    }

    /** Servidores listos para la API de Claude, con el token refrescado si hacía falta. */
    suspend fun forApi(): List<McpServer> = ready { it.usableByApi }

    /** Lo activo para Claude Code, con los mismos cuidados: ningún token caducado. */
    suspend fun forClaudeCode(): ExtensionsData {
        val servers = ready { it in ExtensionsData(servers = listOf(it)).activeServers }
        return ExtensionsData(skills = extensions.data.value.activeSkills, servers = servers)
    }

    /** Deja fuera (y avisa) los servidores sin sesión válida: uno solo rompería todo el mensaje. */
    private suspend fun ready(usable: (McpServer) -> Boolean): List<McpServer> =
        extensions.data.value.servers.filter(usable).mapNotNull { server ->
            when (val renewed = renew(server.name)) {
                is Renewed.Ready -> renewed.server.takeIf(usable)
                Renewed.Expired -> null.also { notify(tr("{0}: la sesión caducó. Inicia sesión otra vez en Conexiones.", server.name)) }
                Renewed.Offline -> null.also { notify(tr("{0}: no pude renovar la sesión. Este mensaje va sin esa conexión.", server.name)) }
                Renewed.Unavailable -> null
            }
        }

    private sealed interface Renewed {
        data class Ready(val server: McpServer) : Renewed

        /** El servidor ya no acepta la sesión: se borró y hay que iniciar otra. */
        data object Expired : Renewed

        /** Caducada, pero el fallo es pasajero: se conserva para el próximo intento. */
        data object Offline : Renewed

        /** Se quitó o todavía no inició sesión: la pantalla ya lo dice. */
        data object Unavailable : Renewed
    }

    /** Token al día para [name]. De uno en uno: un refresco repetido puede invalidar la sesión. */
    private suspend fun renew(name: String): Renewed = refreshLock.withLock {
        val server = find(name) ?: return Renewed.Unavailable
        if (server.oauth == null) return Renewed.Ready(server)
        if (server.token.isBlank()) return Renewed.Unavailable
        val ready = try {
            oauth.fresh(server)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ((e as? OAuthException)?.rejected == true) {
                replaceSession(server, "", server.oauth.copy(refreshToken = "", expiresAt = 0))
                return Renewed.Expired
            }
            return if (oauth.expired(server)) Renewed.Offline else Renewed.Ready(server)
        }
        if (oauth.expired(ready)) {
            // Caducó y el servidor nunca dio cómo renovarla.
            replaceSession(server, "", server.oauth.copy(refreshToken = "", expiresAt = 0))
            return Renewed.Expired
        }
        if (ready != server) replaceSession(server, ready.token, ready.oauth)
        Renewed.Ready(ready)
    }

    /** Solo si nadie cerró o cambió la sesión mientras tanto; las herramientas elegidas no se tocan. */
    private fun replaceSession(old: McpServer, token: String, session: McpOAuth?) = edit(old.name) {
        if (it.token == old.token && it.oauth == old.oauth) it.copy(token = token, oauth = session) else it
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
        if (Canvas.normalizeUrl(config.baseUrl) == null) return say(tr("Escribe la dirección de Canvas con https://"))
        if (config.token.isBlank()) return say(tr("Pega tu token de Canvas."))
        state.update { it.copy(canvasBusy = true) }
        scope.launch {
            canvas.whoAmI(config)
                .onSuccess { user ->
                    val current = canvasSettings.config.value
                    if (current.baseUrl == config.baseUrl && current.token == config.token) {
                        canvasSettings.save(current.copy(userName = user))
                        say(tr("Canvas conectado como {0}.", user))
                    }
                }
                .onFailure { say((it as? CanvasException)?.message ?: tr("No se pudo conectar con Canvas.")) }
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
