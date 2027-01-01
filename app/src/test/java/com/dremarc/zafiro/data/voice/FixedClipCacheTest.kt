package com.dremarc.zafiro.data.voice

import com.dremarc.zafiro.i18n.I18n
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FixedClipCacheTest {

    private val audio = byteArrayOf(1, 2, 3)
    private val key = ClipKey(TtsEngine.GEMINI, "Kore", "es-PE")

    @Before
    fun spanish() = I18n.use(I18n.BASE, emptyMap())

    @Test
    fun cachesOnlyTheFixedListoClip() {
        val cache = FixedClipCache()
        assertTrue(cache.isCacheable("Listo."))
        cache.put(key, "Listo.", audio)
        assertArrayEquals(audio, cache.get(key, "Listo."))
        listOf("Listo", "Listo, 7:00 a. m.", "Abriendo WhatsApp.", "Hola", "").forEach {
            assertFalse(it, cache.isCacheable(it))
            cache.put(key, it, audio)
            assertNull(it, cache.get(key, it))
        }
        assertEquals(1, cache.size())
    }

    @Test
    fun isKeyedByEngineVoiceAndLanguage() {
        val cache = FixedClipCache()
        cache.put(key, "Listo.", audio)
        assertNull(cache.get(key.copy(engine = TtsEngine.ELEVENLABS), "Listo."))
        assertNull(cache.get(key.copy(voice = "Puck"), "Listo."))
        assertNull(cache.get(key.copy(language = "en-US"), "Listo."))
        assertArrayEquals(audio, cache.get(ClipKey(TtsEngine.GEMINI, "Kore", "es-PE"), "Listo."))
        val other = byteArrayOf(9)
        cache.put(key.copy(voice = "Puck"), "Listo.", other)
        assertArrayEquals(audio, cache.get(key, "Listo."))
        assertArrayEquals(other, cache.get(key.copy(voice = "Puck"), "Listo."))
    }

    @Test
    fun ignoresEmptyAudioAndStaysSmall() {
        val cache = FixedClipCache(maxEntries = 2)
        cache.put(key, "Listo.", ByteArray(0))
        assertEquals(0, cache.size())
        cache.put(key.copy(voice = "a"), "Listo.", audio)
        cache.put(key.copy(voice = "b"), "Listo.", audio)
        cache.put(key.copy(voice = "c"), "Listo.", audio)
        assertEquals(2, cache.size())
        assertNull(cache.get(key.copy(voice = "a"), "Listo."))
    }

    @Test
    fun followsTheTranslatedFixedText() {
        val cache = FixedClipCache(fixedText = { "Done." })
        cache.put(key, "Done.", audio)
        assertNull(cache.get(key, "Listo."))
        assertArrayEquals(audio, cache.get(key, "Done."))
    }
}
