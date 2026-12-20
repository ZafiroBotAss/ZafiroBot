package com.dremarc.zafiro.domain.model

import com.dremarc.zafiro.data.messaging.TelegramConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsToStringTest {
    @Test fun secretsNeverAppear() {
        val s = AppSettings(
            apiKey = "sk-ant-SECRET",
            telegramToken = "123:BOTSECRET",
            telegramChatId = "55555555",
            freeAi = mapOf(FreeProvider.GROQ to FreeProviderSettings(apiKeys = listOf("gsk_SECRET"))),
        )
        val text = s.toString()
        for (secret in listOf("SECRET", "55555555")) assertFalse(text, text.contains(secret))
        assertTrue(text.contains("apiKey=set"))
        val cfg = TelegramConfig.from(s).toString()
        assertFalse(cfg, cfg.contains("BOTSECRET") || cfg.contains("55555555"))
    }
}
