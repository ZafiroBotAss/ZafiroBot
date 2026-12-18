package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.FreeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyRotationTest {
    private val keys = listOf("a", "b", "c")

    @Test
    fun startsWithFirstKeyByDefault() {
        assertEquals(keys, KeyRotation().order(FreeProvider.GROQ, keys))
    }

    @Test
    fun startsFromLastGoodKeyAndWrapsAround() {
        val rotation = KeyRotation()
        rotation.markGood(FreeProvider.GROQ, "c")
        assertEquals(listOf("c", "a", "b"), rotation.order(FreeProvider.GROQ, keys))
        rotation.markGood(FreeProvider.GROQ, "b")
        assertEquals(listOf("b", "c", "a"), rotation.order(FreeProvider.GROQ, keys))
    }

    @Test
    fun rememberedKeyIsPerProvider() {
        val rotation = KeyRotation()
        rotation.markGood(FreeProvider.GROQ, "b")
        assertEquals(keys, rotation.order(FreeProvider.GEMINI, keys))
    }

    @Test
    fun removedKeyFallsBackToOriginalOrder() {
        val rotation = KeyRotation()
        rotation.markGood(FreeProvider.GROQ, "zzz")
        assertEquals(keys, rotation.order(FreeProvider.GROQ, keys))
    }

    @Test
    fun singleAndNoKeys() {
        val rotation = KeyRotation()
        rotation.markGood(FreeProvider.GROQ, "a")
        assertEquals(listOf("a"), rotation.order(FreeProvider.GROQ, listOf("a")))
        assertEquals(emptyList<String>(), rotation.order(FreeProvider.GROQ, emptyList()))
    }

    @Test
    fun rotatesOnlyOnAuthAndLimitErrors() {
        listOf(401, 402, 403, 429).forEach { assertTrue(KeyRotation.shouldRotate(it)) }
        listOf(200, 400, 404, 500, 503).forEach { assertFalse(KeyRotation.shouldRotate(it)) }
    }
}
