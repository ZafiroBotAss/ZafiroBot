package com.dremarc.zafiro.data.extensions

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.net.URI

/** Instrucciones reutilizables que Claude carga cuando hacen falta. Solo texto. */
@Serializable
data class Skill(val name: String, val description: String, val body: String, val enabled: Boolean = true)

/**
 * Servidor MCP remoto. [tools] son las que anunció al probarlo; solo [allowed] se pueden usar,
 * y ninguna viene marcada: el usuario las elige.
 */
@Serializable
data class McpServer(
    val name: String,
    val url: String,
    val token: String = "",
    val sse: Boolean = false,
    val enabled: Boolean = true,
    val tools: List<String> = emptyList(),
    val allowed: List<String> = emptyList(),
    /** Inicio de sesión con OAuth (pantalla Conexiones). Null si el token se pegó a mano o no hace falta. */
    val oauth: McpOAuth? = null,
) {
    // El token nunca aparece en registros.
    override fun toString(): String = "McpServer($name, $url, token=${if (token.isBlank()) "vacío" else "***"})"

    /**
     * La API de Claude se conecta desde los servidores de Anthropic: solo sirve HTTPS público
     * (ni `localhost` ni SSE antiguo) y solo con herramientas elegidas.
     */
    val usableByApi: Boolean
        get() = enabled && allowed.isNotEmpty() && !sse && isServerUrl(url) && url.trim().startsWith("https://")

    val signedInForApi: Boolean get() = usableByApi && (oauth == null || token.isNotBlank())
}

/**
 * Datos de OAuth de un servidor. Se guardan cifrados junto al token (ExtensionsStore).
 * [clientSecret] solo existe cuando el usuario pega el de su propio cliente (por ejemplo, Google).
 */
@Serializable
data class McpOAuth(
    val clientId: String = "",
    val clientSecret: String = "",
    val authorizationEndpoint: String = "",
    val tokenEndpoint: String = "",
    val registrationEndpoint: String = "",
    val scopes: String = "",
    val redirectUri: String = "",
    /** Se manda `resource` (RFC 8707) solo si el servidor publicó sus metadatos de recurso protegido. */
    val resource: String = "",
    val refreshToken: String = "",
    /** Milisegundos desde 1970; 0 = no caduca o no se sabe. */
    val expiresAt: Long = 0,
    /** Emisor conocido (por ejemplo, Google) cuando el servidor no publica metadatos. */
    val issuer: String = "",
    /** Pide un token de refresco con los parámetros que usa Google. */
    val google: Boolean = false,
    /** [clientId] lo dio el registro dinámico: se puede volver a registrar si cambia la redirección. */
    val registered: Boolean = false,
) {
    override fun toString(): String = "McpOAuth(clientId=${if (clientId.isBlank()) "vacío" else "***"}, signedIn=${refreshToken.isNotBlank()})"
}

@Serializable
data class ExtensionsData(val skills: List<Skill> = emptyList(), val servers: List<McpServer> = emptyList()) {
    val activeSkills: List<Skill> get() = skills.filter { it.enabled }
    val activeServers: List<McpServer> get() = servers.filter { it.enabled && it.allowed.isNotEmpty() }
    val usable: Boolean get() = activeSkills.isNotEmpty() || activeServers.isNotEmpty()
}

/** Lo que se añade a `claude -p` cuando el chat usa extensiones. */
data class ChatExtensions(
    val hasSkills: Boolean,
    /** JSON para `--mcp-config`; los tokens van como `${'$'}{VAR}`. */
    val mcpConfig: String?,
    val allowed: List<String>,
    val blocked: List<String>,
    /** Variables de entorno con los tokens. */
    val secrets: Map<String, String>,
)

private val NAME = Regex("[a-z0-9][a-z0-9-]{0,47}")

/** Nombre válido para carpeta de skill y para el prefijo `mcp__nombre__`. */
fun isExtensionName(name: String): Boolean = NAME.matches(name)

private val TOOL = Regex("[A-Za-z0-9_-]{1,128}")

/** Una coma o un espacio en el nombre colaría otra herramienta en `--allowedTools`. */
fun isToolName(name: String): Boolean = TOOL.matches(name)

/** HTTPS siempre; HTTP solo en el propio teléfono. Sin usuario ni clave en la dirección. */
fun isServerUrl(url: String): Boolean {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    val host = uri.host ?: return false
    if (uri.rawUserInfo != null) return false
    return uri.scheme == "https" || (uri.scheme == "http" && host in setOf("localhost", "127.0.0.1"))
}

fun toolId(server: String, tool: String) = "mcp__${server}__$tool"

/** Lee un SKILL.md pegado o importado: cabecera con name y description, y el texto. */
fun parseSkillFile(text: String): Skill? {
    val clean = text.replace("\r\n", "\n").trim()
    if (!clean.startsWith("---\n")) return null
    val end = clean.indexOf("\n---", 4)
    if (end < 0) return null
    val header = clean.substring(4, end).lines().mapNotNull { line ->
        val key = line.substringBefore(':', "").trim()
        if (key.isEmpty() || line.startsWith(" ")) null
        else key to line.substringAfter(':').trim().removeSurrounding("\"").removeSurrounding("'")
    }.toMap()
    val name = header["name"]?.lowercase()?.replace(' ', '-')?.takeIf(::isExtensionName) ?: return null
    val body = clean.substring(end + 4).trim()
    if (body.isEmpty()) return null
    return Skill(name, header["description"].orEmpty(), body)
}

/**
 * SKILL.md que se escribe para Claude Code. La cabecera la genera la app: así un archivo importado
 * no puede concederse herramientas. También se anula la sintaxis que ejecuta comandos al cargar.
 */
fun skillFile(skill: Skill): String {
    val description = JsonPrimitive(skill.description.replace('\n', ' ').ifBlank { skill.name }).toString()
    val body = skill.body.replace("!`", "! `").replace("```!", "```")
    return "---\nname: ${skill.name}\ndescription: $description\n---\n$body\n"
}

/** Configuración de lo activo. Los servidores sin herramientas elegidas no se conectan. */
fun chatExtensions(data: ExtensionsData): ChatExtensions? {
    if (!data.usable) return null
    val servers = data.activeServers
    return ChatExtensions(
        hasSkills = data.activeSkills.isNotEmpty(),
        mcpConfig = if (servers.isEmpty()) null else mcpConfig(servers),
        allowed = servers.flatMap { server -> server.allowed.filter(::isToolName).map { toolId(server.name, it) } },
        blocked = servers.flatMap { server ->
            (server.tools - server.allowed.toSet()).filter(::isToolName).map { toolId(server.name, it) }
        },
        secrets = mcpSecrets(servers),
    )
}

internal fun mcpConfig(servers: List<McpServer>): String = buildJsonObject {
    putJsonObject("mcpServers") {
        servers.forEachIndexed { index, server ->
            putJsonObject(server.name) {
                put("type", if (server.sse) "sse" else "http")
                put("url", server.url.trim())
                if (server.token.isNotBlank()) {
                    putJsonObject("headers") { put("Authorization", "Bearer \${${secretName(index)}}") }
                }
            }
        }
    }
}.toString()

internal fun mcpSecrets(servers: List<McpServer>): Map<String, String> =
    servers.mapIndexedNotNull { index, server ->
        if (server.token.isBlank()) null else secretName(index) to server.token.trim()
    }.toMap()

private fun secretName(index: Int) = "ZMCP_$index"
