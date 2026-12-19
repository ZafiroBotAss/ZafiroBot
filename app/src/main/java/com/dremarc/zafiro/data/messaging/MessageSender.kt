package com.dremarc.zafiro.data.messaging

interface MessageSender {
    suspend fun send(recipientId: String, text: String): Result<Unit>
}

class MessageSendException(message: String) : Exception(message)
