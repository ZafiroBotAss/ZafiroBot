package com.dremarc.zafiro.data.messaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramSenderLogicTest {
    @Test fun shortTextIsOnePart() = assertEquals(listOf("hola"), splitForTelegram("hola"))

    @Test fun longTextIsChunkedInOrder() {
        val text = "a".repeat(4096) + "b".repeat(4096) + "c"
        val parts = splitForTelegram(text)
        assertEquals(3, parts.size)
        assertTrue(parts.all { it.length <= 4096 })
        assertEquals(text, parts.joinToString(""))
    }

    @Test fun neverSplitsSurrogatePairs() {
        val text = "a".repeat(4095) + "😀" + "z"
        val parts = splitForTelegram(text)
        assertEquals(text, parts.joinToString(""))
        assertTrue(parts.none { it.last().isHighSurrogate() })
    }

    @Test fun errorTextIsHonest() {
        assertTrue(telegramError(400, """{"description":"Bad Request: message is too long"}""").contains("largo"))
        assertTrue(telegramError(400, """{"description":"Bad Request: chat not found"}""").contains("chat"))
        assertFalse(telegramError(400, """{"description":"Bad Request: message is too long"}""").contains("chat de destino"))
        assertFalse(telegramError(401, "tok123").contains("tok123"))
    }
}
