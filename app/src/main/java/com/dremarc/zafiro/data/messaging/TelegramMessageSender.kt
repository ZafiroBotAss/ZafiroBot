package com.dremarc.zafiro.data.messaging

import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class TelegramMessageSender(
    client: OkHttpClient,
    private val config: () -> TelegramConfig,
) : MessageSender {

    private val http = client.newBuilder()
        .callTimeout(20, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    override suspend fun send(recipientId: String, text: String): Result<Unit> = withContext(Dispatchers.IO) {
        val current = config()
        if (!current.ready) return@withContext Result.failure(MessageSendException(tr("Falta el token del bot de Telegram. Añádelo en Ajustes.")))
        if (recipientId.isBlank()) return@withContext Result.failure(MessageSendException(tr("Falta el destinatario del mensaje.")))
        try {
            val url = "https://api.telegram.org".toHttpUrl().newBuilder()
                .addPathSegment("bot${current.token}")
                .addPathSegment("sendMessage")
                .build()
            val body = buildJsonObject {
                put("chat_id", recipientId)
                put("text", text)
            }.toString().toRequestBody(JSON)
            http.newCall(Request.Builder().url(url).post(body).build()).execute().use { response ->
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(MessageSendException(errorFor(response.code)))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(MessageSendException(tr("Sin conexión. Revisa tu internet e inténtalo de nuevo.")))
        } catch (e: Exception) {
            Result.failure(MessageSendException(tr("No se pudo enviar el mensaje")))
        }
    }

    private fun errorFor(code: Int): String = when (code) {
        400 -> tr("Telegram rechazó el mensaje: revisa el chat de destino.")
        401, 404 -> tr("El token del bot de Telegram no es válido.")
        403 -> tr("El bot no puede escribir en ese chat. Envíale /start primero.")
        429 -> tr("Demasiados envíos seguidos. Espera un momento.")
        else -> tr("Telegram respondió con un error ({0}).", code)
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
