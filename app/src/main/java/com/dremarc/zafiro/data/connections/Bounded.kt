package com.dremarc.zafiro.data.connections

import com.dremarc.zafiro.i18n.tr
import okhttp3.OkHttpClient
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Tope de una respuesta: un servidor ajeno no debe llenar la memoria del teléfono. */
internal const val MAX_RESPONSE_BYTES = 2L * 1024 * 1024

internal class TooLargeException : IOException(tr("La respuesta del servidor es demasiado grande."))

/** Cuerpo de la respuesta que falla al pasar de [max] bytes ya descomprimidos. */
internal fun Response.limitedSource(max: Long = MAX_RESPONSE_BYTES): BufferedSource {
    val source = body?.source() ?: return Buffer()
    return object : ForwardingSource(source) {
        private var total = 0L

        override fun read(sink: Buffer, byteCount: Long): Long {
            val read = super.read(sink, byteCount)
            if (read > 0) total += read
            if (total > max) throw TooLargeException()
            return read
        }
    }.buffer()
}

internal fun Response.limitedText(max: Long = MAX_RESPONSE_BYTES): String = limitedSource(max).readUtf8()

/** Mismo cliente con plazo total, y sin pasar nunca de HTTPS a HTTP en una redirección. */
internal fun OkHttpClient.bounded(seconds: Long): OkHttpClient =
    newBuilder().callTimeout(seconds, TimeUnit.SECONDS).followSslRedirects(false).build()

private val BLANKS = Regex("[\\p{Cntrl}\\p{Cf}\\u2028\\u2029\\s]+")

/** Texto de fuera en una sola línea, sin caracteres de control ni invisibles. */
internal fun oneLine(text: String, max: Int): String = text.replace(BLANKS, " ").trim().take(max)
