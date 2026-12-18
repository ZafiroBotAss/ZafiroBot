package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.FreeProvider
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ProviderConnectionTesterTest {
    private val modelsJson = """{"data":[{"id":"models/gemini-3.8-flash"},{"id":"models/gemini-embedding-001"},{"id":"models/gemini-helium"}]}"""

    private fun client(urls: MutableList<String>, reply: (String) -> Pair<Int, String>): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            val key = chain.request().header("Authorization").orEmpty().removePrefix("Bearer ")
            urls += chain.request().url.toString()
            val (code, body) = reply(key)
            Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("m")
                .body(body.toResponseBody()).build()
        }.build()

    @Test
    fun reportsEachKeyWithStatusAndModels() {
        val urls = mutableListOf<String>()
        val c = client(urls) { key ->
            if (key == "good") 200 to modelsJson
            else 400 to """[{"error":{"code":400,"message":"API key not valid. Please pass a valid API key."}}]"""
        }
        val result = runBlocking { ProviderConnectionTester(c).test(FreeProvider.GEMINI, listOf("good", "bad")) }
        assertEquals(2, result.size)
        assertTrue(result[0].ok)
        assertEquals(listOf("gemini-3.8-flash", "gemini-embedding-001", "gemini-helium"), result[0].models)
        assertFalse(result[1].ok)
        assertEquals(400, result[1].code)
        assertEquals("API key not valid. Please pass a valid API key.", result[1].message)
        assertTrue(urls.all { it == "https://generativelanguage.googleapis.com/v1beta/openai/models" })
    }

    @Test
    fun networkFailureHasCodeZeroAndNoKey() {
        val c = OkHttpClient.Builder().addInterceptor { throw IOException("boom secret-key") }.build()
        val result = runBlocking { ProviderConnectionTester(c).test(FreeProvider.GROQ, listOf("secret-key")) }
        assertEquals(0, result[0].code)
        assertFalse(result[0].message.orEmpty().contains("secret-key"))
    }

    @Test
    fun suggestsOnlyChatModels() {
        val ids = ProviderConnectionTester.parseModelIds(modelsJson)
        assertEquals(listOf("gemini-3.8-flash", "gemini-helium"), ProviderConnectionTester.suggestedGemini(ids))
    }
}
