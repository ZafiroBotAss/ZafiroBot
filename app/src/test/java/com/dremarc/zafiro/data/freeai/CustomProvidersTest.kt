package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.data.settings.CustomProvidersCodec
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.domain.model.FreeProvider
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CustomProvidersTest {

    private val custom = CustomProvider("u1", "Mi IA", "https://api.example.com/v1", "modelo", "clave-secreta")

    @Test
    fun baseUrlRequiresHttpsExceptLoopback() {
        assertEquals("https://api.example.com/v1", normalizeBaseUrl(" https://API.example.com/v1/ "))
        assertEquals("https://api.example.com/v1", normalizeBaseUrl("https://api.example.com/v1/chat/completions"))
        assertEquals("http://127.0.0.1:8080/v1", normalizeBaseUrl("http://127.0.0.1:8080/v1"))
        listOf(
            "http://api.example.com/v1",
            "http://localhost:8080/v1",
            "http://192.168.1.2/v1",
            "https://user:pass@api.example.com/v1",
            "https://api.example.com/v1?key=1",
            "https://api.example.com/v1#x",
            "https://evil.com\\@good.com/v1",
            "ftp://api.example.com",
            "api.example.com/v1",
            "",
        ).forEach { assertNull(it, normalizeBaseUrl(it)) }
    }

    @Test
    fun shownHostIsTheRealOne() {
        assertEquals("api.example.com", hostOf("https://api.example.com/v1"))
        assertEquals("127.0.0.1:8080", hostOf("http://127.0.0.1:8080/v1"))
        assertEquals("evil.com", hostOf(normalizeBaseUrl("https://evil.com/api.openai.com")!!))
    }

    @Test
    fun namesCannotImpersonateBuiltInsOrResponseMarks() {
        assertEquals("Mi IA", cleanProviderName("  Mi_ IA\n "))
        listOf("", "  ", "groq", "Claude Code", "OpenCode", "Mi Google", "Extensiones", "_").forEach {
            assertNull(it, cleanProviderName(it))
        }
    }

    @Test
    fun codecRoundTripsAndSurvivesGarbage() {
        val list = listOf(custom, custom.copy(uid = "u2", auto = true))
        assertEquals(list, CustomProvidersCodec.decode(CustomProvidersCodec.encode(list)))
        assertEquals(emptyList<CustomProvider>(), CustomProvidersCodec.decode(null))
        assertEquals(emptyList<CustomProvider>(), CustomProvidersCodec.decode("no es json"))
        assertEquals(emptyList<CustomProvider>(), CustomProvidersCodec.decode("[{},1]"))
    }

    @Test
    fun keysNeverAppearInToString() {
        assertFalse("clave-secreta" in custom.toString())
        assertFalse("clave-secreta" in AppSettings(customProviders = listOf(custom)).toString())
    }

    @Test
    fun bundledCatalogIsValid() {
        val asset = File("src/main/assets/${ProviderCatalog.ASSET}").readText()
        val catalog = ProviderCatalog.parse(asset)
        assertTrue(catalog.size > 100)
        assertTrue(catalog.all { it.url.startsWith("https://") && "\${" !in it.url && it.models.isNotEmpty() })
        val builtIn = FreeProvider.values().map { it.baseUrl }.toSet()
        assertTrue(catalog.none { it.url in builtIn })
        assertEquals(catalog, ProviderCatalog.search(catalog, " "))
        assertTrue(ProviderCatalog.search(catalog, catalog.first().name.uppercase()).isNotEmpty())
    }

    private fun client(seen: MutableList<Request>, replies: (Request, Int) -> Pair<Int, String>): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(
            Interceptor { chain ->
                val request = chain.request()
                seen += request
                val (code, body) = replies(request, seen.size)
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("x")
                    .body(body.toResponseBody("text/event-stream".toMediaType())).build()
            },
        ).build()

    private val sse = "data: {\"choices\":[{\"delta\":{\"content\":\"hola\"}}]}\n\ndata: [DONE]\n\n"

    private fun body(request: Request) = Buffer().also { request.body!!.writeTo(it) }.readUtf8()

    private fun ask(http: OkHttpClient, provider: CustomProvider = custom) = runBlocking {
        OpenAiCompatibleClient(http).stream(provider, AppSettings(), emptyList(), "hola", emptyList()).toList()
    }

    @Test
    fun customProviderSendsItsKeyAndModelToItsUrl() {
        val seen = mutableListOf<Request>()
        ask(client(seen) { _, _ -> 200 to sse })
        assertEquals("https://api.example.com/v1/chat/completions", seen.single().url.toString())
        assertEquals("Bearer clave-secreta", seen.single().header("Authorization"))
        assertTrue("\"model\":\"modelo\"" in body(seen.single()))
    }

    @Test
    fun retryUsesMaxCompletionTokensWhenTheServerAsks() {
        val seen = mutableListOf<Request>()
        ask(
            client(seen) { _, n ->
                if (n == 1) 400 to "{\"error\":{\"message\":\"use max_completion_tokens\"}}" else 200 to sse
            },
        )
        assertTrue("\"max_tokens\"" in body(seen[0]))
        assertTrue("\"max_completion_tokens\"" in body(seen[1]))
    }

    @Test(expected = ChatException::class)
    fun cleartextCustomUrlIsNeverCalled() {
        ask(client(mutableListOf()) { _, _ -> error("no debe llamarse") }, custom.copy(url = "http://api.example.com"))
    }

    @Test
    fun customProvidersDoNotFollowRedirects() {
        assertFalse(OkHttpClient().forProvider(custom).followRedirects)
        assertTrue(OkHttpClient().forProvider(FreeProvider.GROQ).followRedirects)
    }
}
