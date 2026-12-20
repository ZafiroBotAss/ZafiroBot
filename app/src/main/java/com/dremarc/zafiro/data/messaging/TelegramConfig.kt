package com.dremarc.zafiro.data.messaging

import com.dremarc.zafiro.BuildConfig
import com.dremarc.zafiro.domain.messaging.ContactBook
import com.dremarc.zafiro.domain.model.AppSettings

// local.properties keys (debug builds only): TELEGRAM_BOT_TOKEN, TELEGRAM_DEFAULT_CHAT_ID
data class TelegramConfig(
    val token: String,
    val defaultChatId: String,
    val contacts: Map<String, String>,
) {
    val ready: Boolean get() = token.isNotBlank()

    override fun toString(): String =
        "TelegramConfig(token=${if (token.isBlank()) "empty" else "set"}, defaultChatId=${if (defaultChatId.isBlank()) "empty" else "set"}, contacts=${contacts.size})"

    companion object {
        fun from(settings: AppSettings) = TelegramConfig(
            token = settings.telegramToken.trim().ifBlank { BuildConfig.TELEGRAM_BOT_TOKEN },
            defaultChatId = settings.telegramChatId.trim().ifBlank { BuildConfig.TELEGRAM_DEFAULT_CHAT_ID },
            contacts = ContactBook.parse(settings.telegramContacts),
        )
    }
}
