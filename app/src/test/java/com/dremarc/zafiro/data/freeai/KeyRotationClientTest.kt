package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.StreamEvent
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class KeyRotationClientTest {
    private val ok = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"Hola\"}}]}\n\ndata: [DONE]\n\n"

    private fun clientWith(codes: Map<String, Int>, seen: MutableList<String>): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            val key = chain.request().header("Authorization").orEmpty().removePrefix("Bearer ")
            seen += key
            val code = codes[key] ?: 200
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("m")
                .body((if (code == 200) ok else "").toResponseBody())
                .build()
        }.build()

    private fun settings(vararg keys: String) =
        AppSettings(freeAi = mapOf(FreeProvider.GROQ to FreeProviderSettings(apiKeys = keys.toList())))

    private fun run(client: OkHttpClient, rotation: KeyRotation, s: AppSettings): List<StreamEvent> = runBlocking {
        OpenAiCompatibleClient(client, rotation).stream(FreeProvider.GROQ, s, emptyList(), "hola", emptyList()).toList()
    }

    @Test
    fun movesToNextKeyOnRateLimitAndRemembersIt() {
        val seen = mutableListOf<String>()
        val rotation = KeyRotation()
        val client = clientWith(mapOf("k1" to 429), seen)
        val events = run(client, rotation, settings("k1", "k2"))
        assertTrue(events.any { it is StreamEvent.TextDelta })
        assertEquals(listOf("k1", "k2"), seen)
        seen.clear()
        run(client, rotation, settings("k1", "k2"))
        assertEquals(listOf("k2"), seen)
    }

    @Test
    fun surfacesLastErrorWhenAllKeysFail() {
        val seen = mutableListOf<String>()
        val client = clientWith(mapOf("k1" to 429, "k2" to 401), seen)
        try {
            run(client, KeyRotation(), settings("k1", "k2"))
            fail("debía fallar")
        } catch (e: ChatException) {
            assertTrue(e.error === AppError.InvalidApiKey)
            assertTrue("k1" !in e.message.orEmpty() && "k2" !in e.message.orEmpty())
        }
        assertEquals(listOf("k1", "k2"), seen)
    }

    @Test
    fun serverErrorDoesNotRotate() {
        val seen = mutableListOf<String>()
        val client = clientWith(mapOf("k1" to 500), seen)
        try {
            run(client, KeyRotation(), settings("k1", "k2"))
            fail("debía fallar")
        } catch (e: ChatException) {
            assertTrue(e.error is AppError.Server)
        }
        assertEquals(listOf("k1"), seen)
    }
}
