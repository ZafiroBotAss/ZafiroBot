package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

class StopRequestTest {

    /** Parar debe abortar la llamada aunque el servidor todavía no haya contestado. */
    @Test
    fun stopAbortsASilentServer() {
        ServerSocket(0).use { server ->
            val client = OkHttpClient.Builder()
                .readTimeout(60, TimeUnit.SECONDS)
                // Todo va al servidor local, que acepta la conexión y calla.
                .addInterceptor { chain ->
                    val local = chain.request().newBuilder().url("http://127.0.0.1:${server.localPort}/").build()
                    chain.proceed(local)
                }
                .build()
            val settings = AppSettings(freeAi = mapOf(FreeProvider.GROQ to FreeProviderSettings(apiKeys = listOf("k"))))
            runBlocking {
                val job = launch(Dispatchers.IO) {
                    OpenAiCompatibleClient(client).stream(FreeProvider.GROQ, settings, emptyList(), "hola", emptyList())
                        .collect { }
                }
                delay(1_000)
                withTimeout(10_000) { job.cancelAndJoin() }
            }
        }
    }
}
