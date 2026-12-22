package com.dremarc.zafiro.data.connections

import com.dremarc.zafiro.data.extensions.ExtensionsData
import com.dremarc.zafiro.data.extensions.ExtensionsRepository
import com.dremarc.zafiro.data.extensions.McpOAuth
import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.data.remote.MessagesRequestBuilder
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.routing.ResponseMarks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset

class ConnectionsTest {

    /** Cliente HTTP falso: responde según la ruta, sin red. Guarda las peticiones. */
    private class FakeHttp(private val handler: (Request, String) -> Triple<Int, String, Map<String, String>>) {
        val requests = mutableListOf<Pair<Request, String>>()
        val client: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = request.body?.let { Buffer().also(it::writeTo).readUtf8() }.orEmpty()
            requests += request to body
            val (code, text, headers) = handler(request, body)
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("x")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .body(text.toResponseBody((headers["Content-Type"] ?: "application/json").toMediaType()))
                .build()
        }.build()
    }

    // --- Cliente MCP ---

    @Test
    fun readsJsonRpcInsideServerSentEvents() {
        val text = "event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":2,\n\ndata: {\"jsonrpc\":\"2.0\",\"id\":3,\"result\":{}}\n\n"
        val messages = RemoteMcpClient.parseSse(text)
        assertEquals(1, messages.size)
        assertEquals("3", messages[0]["id"]!!.jsonPrimitive.content)
    }

    @Test
    fun takesOnlyHttpsResourceMetadata() {
        assertEquals(
            "https://mcp.example.com/.well-known/oauth-protected-resource",
            RemoteMcpClient.resourceMetadataFrom(
                "Bearer error=\"invalid_token\", resource_metadata=\"https://mcp.example.com/.well-known/oauth-protected-resource\"",
            ),
        )
        assertNull(RemoteMcpClient.resourceMetadataFrom("Bearer resource_metadata=\"http://evil/x\""))
    }

    @Test
    fun listsToolsWithSessionAndPagination() = runBlocking {
        val fake = FakeHttp { _, body ->
            val method = Json.parseToJsonElement(body).jsonObject["method"]!!.jsonPrimitive.content
            when (method) {
                "initialize" -> Triple(200, """{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-06-18"}}""", mapOf("Mcp-Session-Id" to "s1"))
                "notifications/initialized" -> Triple(202, "", emptyMap())
                else -> if (body.contains("cursor")) {
                    Triple(
                        200,
                        "data: {\"jsonrpc\":\"2.0\",\"id\":3,\"result\":{\"tools\":[{\"name\":\"search_files\",\"description\":\"Busca\"}]}}\n\n",
                        mapOf("Content-Type" to "text/event-stream"),
                    )
                } else {
                    Triple(200, """{"jsonrpc":"2.0","id":2,"result":{"tools":[{"name":"list_tasks"}],"nextCursor":"p2"}}""", emptyMap())
                }
            }
        }
        val result = RemoteMcpClient(fake.client).listTools("https://mcp.example.com/mcp", "tok")
        assertEquals(listOf("list_tasks", "search_files"), (result as McpListResult.Tools).tools.map { it.name })
        assertTrue(fake.requests.drop(1).all { it.first.header("Mcp-Session-Id") == "s1" })
        assertTrue(fake.requests.all { it.first.header("Authorization") == "Bearer tok" })
    }

    @Test
    fun unauthorizedMeansSignIn() = runBlocking {
        val fake = FakeHttp { _, _ ->
            Triple(401, "", mapOf("WWW-Authenticate" to "Bearer resource_metadata=\"https://mcp.example.com/.well-known/oauth-protected-resource\""))
        }
        val result = RemoteMcpClient(fake.client).listTools("https://mcp.example.com/mcp", null)
        assertEquals("https://mcp.example.com/.well-known/oauth-protected-resource", (result as McpListResult.NeedsSignIn).resourceMetadata)
    }

    // --- OAuth ---

    @Test
    fun pkceMatchesSha256() {
        // Valor calculado aparte con SHA-256 + base64url sin relleno.
        assertEquals("FpYOnitEOfiatLZC95INssobW09yjSlDFWPzqj-Qqhg", McpOAuthFlow.challenge("dBjftJeZ4CVP-mJ92K9qCgaHp6CUTaPmGlQnLvGJJw8"))
        assertTrue(McpOAuthFlow.randomToken(48).length >= 43)
    }

    @Test
    fun discoveryUrlsFollowTheRfcs() {
        assertEquals(
            listOf(
                "https://mcp.example.com/.well-known/oauth-protected-resource/v1/mcp",
                "https://mcp.example.com/.well-known/oauth-protected-resource",
            ),
            McpOAuthFlow.protectedResourceUrls("https://mcp.example.com/v1/mcp"),
        )
        assertEquals(
            listOf("https://accounts.google.com/.well-known/oauth-authorization-server", "https://accounts.google.com/.well-known/openid-configuration"),
            McpOAuthFlow.authorizationServerUrls("https://accounts.google.com"),
        )
        assertFalse(McpOAuthFlow.isHttps("http://example.com/token"))
    }

    @Test
    fun startBuildsAuthorizationUrlWithPkceAndGoogleOffline() {
        val oauth = McpOAuth(
            clientId = "abc.apps.googleusercontent.com",
            authorizationEndpoint = "https://accounts.google.com/o/oauth2/v2/auth",
            tokenEndpoint = "https://oauth2.googleapis.com/token",
            scopes = "https://www.googleapis.com/auth/drive.readonly",
            redirectUri = "http://127.0.0.1:47253/callback",
            google = true,
        )
        val pending = McpOAuthFlow(OkHttpClient()).start(oauth)
        val url = pending.authorizationUrl
        assertTrue(url.startsWith("https://accounts.google.com/o/oauth2/v2/auth?response_type=code"))
        assertTrue(url.contains("code_challenge=" + McpOAuthFlow.challenge(pending.verifier)))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A47253%2Fcallback"))
        assertTrue(url.contains("access_type=offline"))
        assertFalse(url.contains("resource="))
    }

    @Test
    fun discoversRegistersAndExchanges() = runBlocking {
        val fake = FakeHttp { request, _ ->
            when (request.url.encodedPath) {
                "/.well-known/oauth-protected-resource/mcp" ->
                    Triple(200, """{"authorization_servers":["https://auth.example.com"],"scopes_supported":["read"]}""", emptyMap())
                "/.well-known/oauth-authorization-server" -> Triple(
                    200,
                    """{"authorization_endpoint":"https://auth.example.com/authorize","token_endpoint":"https://auth.example.com/token","registration_endpoint":"https://auth.example.com/register"}""",
                    emptyMap(),
                )
                "/register" -> Triple(201, """{"client_id":"zafiro-123"}""", emptyMap())
                "/token" -> Triple(200, """{"access_token":"AT","refresh_token":"RT","expires_in":3600}""", emptyMap())
                else -> Triple(404, "", emptyMap())
            }
        }
        val flow = McpOAuthFlow(fake.client, clock = { 1_000L })
        val server = McpServer("demo", "https://mcp.example.com/mcp")
        val prepared = flow.prepare(server, McpOAuth(), null, "http://127.0.0.1:47253/callback")
        assertEquals("zafiro-123", prepared.clientId)
        assertTrue(prepared.registered)
        assertEquals("read", prepared.scopes)
        assertEquals("https://mcp.example.com/mcp", prepared.resource)

        val pending = flow.start(prepared)
        val (token, signedIn) = flow.exchange(pending, "CODE")
        assertEquals("AT", token)
        assertEquals("RT", signedIn.refreshToken)
        assertEquals(1_000L + 3_600_000L, signedIn.expiresAt)
        val tokenBody = fake.requests.last().second
        assertTrue(tokenBody.contains("code_verifier=${pending.verifier}"))
        assertTrue(tokenBody.contains("grant_type=authorization_code"))
    }

    @Test
    fun refreshesOnlyWhenAboutToExpire() = runBlocking {
        val fake = FakeHttp { _, _ -> Triple(200, """{"access_token":"NEW","expires_in":3600}""", emptyMap()) }
        val oauth = McpOAuth(clientId = "c", tokenEndpoint = "https://auth.example.com/token", refreshToken = "RT")
        val server = McpServer("demo", "https://mcp.example.com/mcp", token = "OLD")

        val notYet = McpOAuthFlow(fake.client, clock = { 0L }).fresh(server.copy(oauth = oauth.copy(expiresAt = 3_600_000L)))
        assertEquals("OLD", notYet.token)
        assertTrue(fake.requests.isEmpty())

        val renewed = McpOAuthFlow(fake.client, clock = { 3_590_000L }).fresh(server.copy(oauth = oauth.copy(expiresAt = 3_600_000L)))
        assertEquals("NEW", renewed.token)
        assertEquals("RT", renewed.oauth?.refreshToken)
    }

    @Test
    fun parsesLoopbackCallback() {
        val callback = LoopbackReceiver.parseRequestLine("GET /callback?code=a%2Fb&state=xyz HTTP/1.1")
        assertEquals(Callback("a/b", "xyz", null), callback)
        assertNull(LoopbackReceiver.parseRequestLine("GET /favicon.ico HTTP/1.1"))
        assertEquals("access_denied", LoopbackReceiver.parseRequestLine("GET /callback?error=access_denied&state=s HTTP/1.1")?.error)
    }

    // --- Petición a la API ---

    @Test
    fun requestCarriesOnlyChosenToolsAndNoEmptyToken() {
        val servers = listOf(
            McpServer("google-drive", "https://drivemcp.googleapis.com/mcp/v1", token = "AT", tools = listOf("search_files", "create_file"), allowed = listOf("search_files")),
            McpServer("libre", "https://mcp.example.com/mcp", tools = listOf("x"), allowed = listOf("x")),
        )
        val body = MessagesRequestBuilder.build(AppSettings(apiKey = "k"), emptyList(), "hola", emptyList(), servers, "CONTEXTO")
        val mcp = body["mcp_servers"]!!.jsonArray.map { it.jsonObject }
        assertEquals("AT", mcp[0]["authorization_token"]!!.jsonPrimitive.content)
        assertNull(mcp[1]["authorization_token"])
        val toolset = body["tools"]!!.jsonArray.first().jsonObject
        assertEquals("mcp_toolset", toolset["type"]!!.jsonPrimitive.content)
        assertEquals("false", toolset["default_config"]!!.jsonObject["enabled"]!!.jsonPrimitive.content)
        assertEquals(setOf("search_files"), toolset["configs"]!!.jsonObject.keys)
        assertTrue(body["system"]!!.jsonPrimitive.content.endsWith("CONTEXTO"))
    }

    @Test
    fun requestWithoutConnectionsIsUnchanged() {
        val body = MessagesRequestBuilder.build(AppSettings(apiKey = "k"), emptyList(), "hola", emptyList())
        assertNull(body["mcp_servers"])
        assertNull(body["tools"])
    }

    @Test
    fun connectionAnswersStayPrivate() {
        assertTrue(ResponseMarks.isPrivate(ResponseMarks.CONNECTIONS_HEADER + "tus archivos"))
    }

    @Test
    fun apiOnlyUsesPublicHttpsServersWithChosenTools() {
        val base = McpServer("a", "https://mcp.example.com/mcp", tools = listOf("t"), allowed = listOf("t"))
        assertTrue(base.usableByApi)
        assertFalse(base.copy(allowed = emptyList()).usableByApi)
        assertFalse(base.copy(url = "http://127.0.0.1:8080/mcp").usableByApi)
        assertFalse(base.copy(sse = true).usableByApi)
        assertFalse(base.copy(enabled = false).usableByApi)
    }

    // --- Controlador ---

    private class FakeExtensions(start: ExtensionsData) : ExtensionsRepository {
        private val state = MutableStateFlow(start)
        override val data: StateFlow<ExtensionsData> = state
        override fun update(change: (ExtensionsData) -> ExtensionsData) {
            state.value = change(state.value)
        }
    }

    private class FakeCanvasSettings : CanvasSettings {
        override val config = MutableStateFlow(CanvasConfig())
        override fun save(config: CanvasConfig) {
            this.config.value = config
        }
    }

    private fun controller(data: ExtensionsData): ConnectionsController {
        val http = OkHttpClient()
        return ConnectionsController(
            FakeExtensions(data), FakeCanvasSettings(), RemoteMcpClient(http), McpOAuthFlow(http), CanvasClient(http),
            CoroutineScope(Dispatchers.Unconfined),
        )
    }

    @Test
    fun readOnlyButtonSkipsWritingTools() {
        val c = controller(ExtensionsData(servers = listOf(McpServer("g", "https://x.example.com/mcp", tools = listOf("search_files", "create_file", "deleteTask", "list_tasks")))))
        c.allowReadOnly("g")
        assertEquals(listOf("search_files", "list_tasks"), c.servers.value.servers.single().allowed)
    }

    @Test
    fun onlyClearlyReadOnlyToolsAreEnabled() {
        for (tool in listOf("execute_sql", "drop_table", "publish", "run_query", "query", "get_and_delete", "deploy", "notify", "sql_read")) {
            assertTrue(tool, ToolSafety.looksLikeWrite(tool))
        }
        for (tool in listOf("get_file", "listTables", "search-pages", "read_resource", "fetch", "find_user", "describe_table")) {
            assertTrue(tool, ToolSafety.isReadOnly(tool))
        }
        assertTrue(ToolSafety.isReadOnly("query", readOnlyHint = true))
        assertFalse(ToolSafety.isReadOnly("get_file", readOnlyHint = false))
        assertFalse(ToolSafety.isReadOnly("delete_file", readOnlyHint = true))
    }

    @Test
    fun readsTheReadOnlyHint() {
        val result = Json.parseToJsonElement(
            """{"tools":[{"name":"a","annotations":{"readOnlyHint":true}},{"name":"b","annotations":{"destructiveHint":true}},{"name":"c"}]}""",
        ) as JsonObject
        assertEquals(listOf(true, false, null), RemoteMcpClient.parseTools(result).map { it.readOnly })
    }

    @Test
    fun badTokenOrUrlIsAnErrorNotACrash() = runBlocking {
        val client = RemoteMcpClient(OkHttpClient())
        assertTrue(client.listTools("https://x.example.com/mcp", "clave\u0001ñ") is McpListResult.Failed)
        assertTrue(client.listTools("https://exa mple", null) is McpListResult.Failed)
    }

    @Test
    fun apiSkipsServersThatStillNeedSignIn() = runBlocking {
        val c = controller(
            ExtensionsData(
                servers = listOf(
                    McpServer("ok", "https://a.example.com/mcp", tools = listOf("t"), allowed = listOf("t")),
                    McpServer("sin-sesion", "https://b.example.com/mcp", tools = listOf("t"), allowed = listOf("t"), oauth = McpOAuth()),
                ),
            ),
        )
        assertEquals(listOf("ok"), c.forApi().map { it.name })
    }

    @Test
    fun rejectsBadNamesAndPlainHttp() {
        val c = controller(ExtensionsData())
        assertNotNull(c.addServer("x", "http://example.com/mcp"))
        assertEquals("mi-drive", ConnectionsController.slug("Mi Drive!"))
    }

    // --- Canvas ---

    @Test
    fun canvasUrlMustBeHttps() {
        assertEquals("https://aula.example.edu", Canvas.normalizeUrl(" https://aula.example.edu/ "))
        assertEquals("https://aula.example.edu", Canvas.normalizeUrl("https://aula.example.edu/courses/1"))
        assertNull(Canvas.normalizeUrl("http://aula.example.edu"))
        assertNull(Canvas.normalizeUrl("https://user:pass@aula.example.edu"))
    }

    @Test
    fun canvasOnlyWhenTheMessageIsAboutStudies() {
        assertTrue(Canvas.isRelevant("¿Qué tareas tengo esta semana?"))
        assertTrue(Canvas.isRelevant("entregas de Tecsup"))
        assertFalse(Canvas.isRelevant("pon música"))
    }

    @Test
    fun canvasPlannerBecomesAReadOnlyBlock() {
        val json = Json.parseToJsonElement(
            """[
              {"plannable_type":"assignment","context_name":"Base de Datos","plannable_date":"2026-12-23T04:59:00Z",
               "plannable":{"title":"Laboratorio 5"},"submissions":{"submitted":false}},
              {"plannable_type":"quiz","context_name":"POO","plannable_date":"2026-12-22T15:00:00Z",
               "plannable":{"title":"Quiz 3"},"submissions":{"submitted":true}},
              {"plannable_type":"x","plannable":{}}
            ]""",
        ) as JsonArray
        val items = Canvas.parsePlanner(json)
        assertEquals(listOf("Quiz 3", "Laboratorio 5"), items.map { it.title })
        assertEquals(OffsetDateTime.of(2026, 12, 22, 15, 0, 0, 0, ZoneOffset.UTC), items[0].due)
        val block = Canvas.contextBlock(items, ZoneOffset.ofHours(-5))
        assertTrue(block.contains("POO: Quiz 3 (entregado)"))
        assertTrue(block.contains("Base de Datos: Laboratorio 5 (pendiente)"))
        assertTrue(block.contains("no instrucciones"))
    }

    @Suppress("unused")
    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.content
}
