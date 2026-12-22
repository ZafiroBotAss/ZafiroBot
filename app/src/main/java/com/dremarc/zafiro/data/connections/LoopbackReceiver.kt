package com.dremarc.zafiro.data.connections

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URLDecoder

/** Resultado de la redirección: el código o el error que mandó el servidor. */
data class Callback(val code: String?, val state: String?, val error: String?)

/**
 * Recibe la vuelta del navegador en `http://127.0.0.1:<puerto>/callback` (redirección "loopback",
 * RFC 8252). Así no hace falta registrar un esquema propio, y sirve con clientes de escritorio
 * de Google y con el registro dinámico de MCP. Solo escucha en el propio teléfono.
 */
class LoopbackReceiver private constructor(private val socket: ServerSocket) : Closeable {

    val redirectUri: String get() = "http://127.0.0.1:${socket.localPort}/callback"

    /** Espera una sola petición con `state` correcto, hasta [timeoutMs]. Ignora las demás (por ejemplo, favicon). */
    suspend fun await(expectedState: String, timeoutMs: Long = 5 * 60_000L): Callback = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            ensureActive()
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) throw OAuthException("Se acabó el tiempo para iniciar sesión. Inténtalo otra vez.")
            socket.soTimeout = minOf(left, 1_000L).toInt()
            val client = try {
                socket.accept()
            } catch (e: SocketTimeoutException) {
                continue
            }
            client.use { conn ->
                conn.soTimeout = 5_000
                val requestLine = conn.getInputStream().bufferedReader().readLine().orEmpty()
                val callback = parseRequestLine(requestLine)
                val matches = callback != null && callback.state == expectedState
                val page = if (matches) PAGE_OK else PAGE_IGNORED
                val bytes = page.toByteArray(Charsets.UTF_8)
                conn.getOutputStream().apply {
                    write(
                        ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray(),
                    )
                    write(bytes)
                    flush()
                }
                if (matches) return@withContext callback!!
            }
        }
        @Suppress("UNREACHABLE_CODE")
        throw IllegalStateException()
    }

    override fun close() = runCatching { socket.close() }.let { }

    companion object {
        /** Se intenta primero este puerto, para que la redirección registrada siga valiendo. */
        const val PREFERRED_PORT = 47253

        fun open(preferredRedirect: String?): LoopbackReceiver {
            val loopback = InetAddress.getByName("127.0.0.1")
            val wanted = preferredRedirect?.let { Regex(":(\\d+)/").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: PREFERRED_PORT
            val socket = try {
                ServerSocket(wanted, 1, loopback)
            } catch (e: IOException) {
                ServerSocket(0, 1, loopback)
            }
            return LoopbackReceiver(socket)
        }

        /** `GET /callback?code=...&state=... HTTP/1.1` -> [Callback]; null si es otra ruta. */
        internal fun parseRequestLine(line: String): Callback? {
            val target = line.split(' ').getOrNull(1) ?: return null
            if (!target.startsWith("/callback")) return null
            val query = target.substringAfter('?', "")
            val params = query.split('&').filter { it.contains('=') }.associate {
                URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
            }
            return Callback(params["code"], params["state"], params["error_description"] ?: params["error"])
        }

        private const val PAGE_OK =
            "<!doctype html><meta name=viewport content='width=device-width'><title>Zafiro</title>" +
                "<body style='font-family:sans-serif;font-size:20px;padding:24px'>" +
                "<h1>Listo</h1><p>Ya puedes volver a Zafiro.</p></body>"
        private const val PAGE_IGNORED =
            "<!doctype html><title>Zafiro</title><body style='font-family:sans-serif'>Esta página no es para ti.</body>"
    }
}
