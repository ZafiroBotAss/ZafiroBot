package com.dremarc.zafiro.data.connections

import com.dremarc.zafiro.data.extensions.McpOAuth
import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Error que se puede mostrar tal cual al usuario. [rejected]: el servidor ya no acepta la sesión guardada. */
class OAuthException(message: String, val rejected: Boolean = false) : IOException(message)

/** Lo que hace falta para abrir el navegador y luego canjear el código. */
data class PendingSignIn(val authorizationUrl: String, val state: String, val verifier: String, val oauth: McpOAuth)

/**
 * Inicio de sesión OAuth 2.1 con PKCE para servidores MCP remotos, como pide la especificación de MCP:
 * 1. metadatos del recurso protegido -> servidor de autorización,
 * 2. metadatos del servidor de autorización (RFC 8414 u OpenID),
 * 3. registro dinámico del cliente (RFC 7591) si no hay uno pegado a mano,
 * 4. navegador + redirección a 127.0.0.1 (ver [LoopbackReceiver]), canje del código y refresco.
 *
 * Los tokens nunca salen de aquí salvo hacia el servidor de tokens y, después, hacia la API de Claude.
 */
class McpOAuthFlow(client: OkHttpClient, private val clock: () -> Long = System::currentTimeMillis) {

    private val http = client.bounded(seconds = 20)
    /** Códigos, secretos y tokens van solo a la dirección anunciada: aquí no se siguen redirecciones. */
    private val direct = http.newBuilder().followRedirects(false).build()

    private val json = Json { ignoreUnknownKeys = true }

    /** Completa [base] con los puntos de acceso del servidor y registra el cliente si hace falta. */
    suspend fun prepare(server: McpServer, base: McpOAuth, resourceMetadataHint: String?, redirectUri: String): McpOAuth =
        withContext(Dispatchers.IO) {
            var oauth = base.copy(redirectUri = redirectUri)
            if (oauth.authorizationEndpoint.isBlank() || oauth.tokenEndpoint.isBlank()) {
                val resource = protectedResource(server.url, resourceMetadataHint)
                val issuer = resource?.issuer ?: base.issuer.ifBlank { origin(server.url) }
                val metadata = authorizationServer(issuer)
                    ?: throw OAuthException(tr("El servidor no publica cómo iniciar sesión."))
                oauth = oauth.copy(
                    authorizationEndpoint = metadata.str("authorization_endpoint").orEmpty(),
                    tokenEndpoint = metadata.str("token_endpoint").orEmpty(),
                    registrationEndpoint = metadata.str("registration_endpoint").orEmpty(),
                    scopes = oauth.scopes.ifBlank { resource?.scopes.orEmpty() },
                    // Google no usa `resource`; el resto de servidores con metadatos sí.
                    resource = if (resource != null && !base.google) server.url.trim() else "",
                )
            }
            if (!isHttps(oauth.authorizationEndpoint) || !isHttps(oauth.tokenEndpoint)) {
                throw OAuthException(tr("El servidor de inicio de sesión no usa HTTPS."))
            }
            if (oauth.clientId.isBlank() || oauth.registered && base.redirectUri != redirectUri) {
                if (!isHttps(oauth.registrationEndpoint)) {
                    throw OAuthException(
                        tr("Este servidor necesita un Client ID. Quita la conexión y agrégala otra vez con tu Client ID."),
                    )
                }
                oauth = oauth.copy(clientId = register(oauth.registrationEndpoint, redirectUri), clientSecret = "", registered = true)
            }
            oauth
        }

    fun start(oauth: McpOAuth): PendingSignIn {
        val verifier = randomToken(48)
        val state = randomToken(24)
        val params = buildList {
            add("response_type" to "code")
            add("client_id" to oauth.clientId)
            add("redirect_uri" to oauth.redirectUri)
            add("code_challenge" to challenge(verifier))
            add("code_challenge_method" to "S256")
            add("state" to state)
            if (oauth.scopes.isNotBlank()) add("scope" to oauth.scopes)
            if (oauth.resource.isNotBlank()) add("resource" to oauth.resource)
            if (oauth.google) {
                add("access_type" to "offline")
                add("prompt" to "consent")
            }
        }
        val separator = if (oauth.authorizationEndpoint.contains('?')) "&" else "?"
        return PendingSignIn(oauth.authorizationEndpoint + separator + encode(params), state, verifier, oauth)
    }

    /** Canjea el código y devuelve el token de acceso con la sesión actualizada. */
    suspend fun exchange(pending: PendingSignIn, code: String): Pair<String, McpOAuth> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", pending.oauth.redirectUri)
            .add("client_id", pending.oauth.clientId)
            .add("code_verifier", pending.verifier)
            .apply {
                if (pending.oauth.clientSecret.isNotBlank()) add("client_secret", pending.oauth.clientSecret)
                if (pending.oauth.resource.isNotBlank()) add("resource", pending.oauth.resource)
            }
            .build()
        tokenRequest(pending.oauth, form)
    }

    /** El token ya caducó, según la hora que dio el servidor. */
    fun expired(server: McpServer): Boolean = server.oauth?.expiresAt?.let { it != 0L && it <= clock() } ?: false

    /** Devuelve el servidor con un token vigente; refresca si caduca en menos de un minuto. */
    suspend fun fresh(server: McpServer): McpServer {
        val oauth = server.oauth ?: return server
        if (oauth.refreshToken.isBlank() || oauth.expiresAt == 0L || oauth.expiresAt - clock() > REFRESH_MARGIN_MS) return server
        return withContext(Dispatchers.IO) {
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", oauth.refreshToken)
                .add("client_id", oauth.clientId)
                .apply {
                    if (oauth.clientSecret.isNotBlank()) add("client_secret", oauth.clientSecret)
                    if (oauth.resource.isNotBlank()) add("resource", oauth.resource)
                }
                .build()
            val (token, updated) = tokenRequest(oauth, form)
            server.copy(token = token, oauth = updated)
        }
    }

    private fun tokenRequest(oauth: McpOAuth, form: FormBody): Pair<String, McpOAuth> {
        val request = Request.Builder().url(oauth.tokenEndpoint).header("Accept", "application/json").post(form).build()
        direct.newCall(request).execute().use { response ->
            val body = response.limitedText()
            val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            if (!response.isSuccessful || obj == null) {
                val reason = obj?.str("error_description") ?: obj?.str("error") ?: "HTTP ${response.code}"
                throw OAuthException(
                    tr("No se pudo iniciar sesión: {0}", oneLine(reason, 160)),
                    rejected = response.code in REJECTED && obj?.str("error") !in TEMPORARY,
                )
            }
            val token = obj.str("access_token") ?: throw OAuthException(tr("El servidor no devolvió un token."))
            val expiresIn = obj.str("expires_in")?.toLongOrNull()
            return token to oauth.copy(
                refreshToken = obj.str("refresh_token") ?: oauth.refreshToken,
                expiresAt = expiresIn?.let { clock() + it * 1000 } ?: 0L,
            )
        }
    }

    private data class Resource(val issuer: String?, val scopes: String)

    private fun protectedResource(serverUrl: String, hint: String?): Resource? {
        for (candidate in listOfNotNull(hint) + protectedResourceUrls(serverUrl)) {
            val obj = getJson(candidate) ?: continue
            val issuer = (obj["authorization_servers"] as? JsonArray)?.firstOrNull()
                ?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?.takeIf(::isHttps)
            val scopes = (obj["scopes_supported"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                .joinToString(" ")
            return Resource(issuer, scopes)
        }
        return null
    }

    private fun authorizationServer(issuer: String): JsonObject? =
        authorizationServerUrls(issuer).firstNotNullOfOrNull { getJson(it)?.takeIf { obj -> obj.str("authorization_endpoint") != null } }

    private fun register(endpoint: String, redirectUri: String): String {
        val body = buildJsonObject {
            put("client_name", "Zafiro")
            putJsonArray("redirect_uris") { add(redirectUri) }
            putJsonArray("grant_types") {
                add("authorization_code")
                add("refresh_token")
            }
            putJsonArray("response_types") { add("code") }
            put("token_endpoint_auth_method", "none")
        }
        val request = Request.Builder().url(endpoint)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        direct.newCall(request).execute().use { response ->
            val obj = runCatching { json.parseToJsonElement(response.limitedText()).jsonObject }.getOrNull()
            return obj?.str("client_id")?.takeIf { response.isSuccessful }
                ?: throw OAuthException(tr("El servidor no aceptó registrar a Zafiro (HTTP {0}).", response.code))
        }
    }

    private fun getJson(url: String): JsonObject? = runCatching {
        http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { response ->
            if (!response.isSuccessful) return null
            json.parseToJsonElement(response.limitedText()).jsonObject
        }
    }.getOrNull()

    companion object {
        private const val REFRESH_MARGIN_MS = 60_000L
        private val REJECTED = setOf(400, 401)
        private val TEMPORARY = setOf("temporarily_unavailable", "server_error", "slow_down")
        private val random = SecureRandom()

        internal fun origin(url: String): String {
            val uri = URI(url.trim())
            val port = if (uri.port == -1) "" else ":${uri.port}"
            return "${uri.scheme}://${uri.host}$port"
        }

        private fun path(url: String): String = URI(url.trim()).rawPath.orEmpty().trimEnd('/')

        /** RFC 9728: primero con la ruta del servidor, luego en la raíz. */
        internal fun protectedResourceUrls(serverUrl: String): List<String> {
            val base = origin(serverUrl) + "/.well-known/oauth-protected-resource"
            val path = path(serverUrl)
            return if (path.isEmpty()) listOf(base) else listOf(base + path, base)
        }

        /** RFC 8414 y OpenID Connect, con y sin la ruta del emisor. */
        internal fun authorizationServerUrls(issuer: String): List<String> {
            val origin = origin(issuer)
            val path = path(issuer)
            return if (path.isEmpty()) {
                listOf("$origin/.well-known/oauth-authorization-server", "$origin/.well-known/openid-configuration")
            } else {
                listOf(
                    "$origin/.well-known/oauth-authorization-server$path",
                    "$origin/.well-known/openid-configuration$path",
                    "$origin$path/.well-known/openid-configuration",
                )
            }
        }

        internal fun challenge(verifier: String): String =
            Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

        internal fun randomToken(bytes: Int): String {
            val buffer = ByteArray(bytes).also(random::nextBytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer)
        }

        private fun encode(params: List<Pair<String, String>>): String =
            params.joinToString("&") { (key, value) -> "${enc(key)}=${enc(value)}" }

        private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        internal fun isHttps(url: String): Boolean = runCatching {
            val uri = URI(url.trim())
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
        }.getOrDefault(false)

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    }
}
