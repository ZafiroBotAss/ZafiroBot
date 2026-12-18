package com.dremarc.zafiro.data.settings

import com.dremarc.zafiro.domain.model.FreeProviderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FreeKeysCodecTest {
    @Test
    fun encodesTrimmedDistinctNonBlankKeys() {
        assertEquals("a\nb", FreeKeysCodec.encode(listOf(" a ", "", "b", "a", "  ")))
        assertEquals("", FreeKeysCodec.encode(emptyList()))
    }

    @Test
    fun decodesListAndOldSingleKey() {
        assertEquals(listOf("a", "b"), FreeKeysCodec.decode("a\nb"))
        assertEquals(listOf("old"), FreeKeysCodec.decode("old"))
        assertEquals(emptyList<String>(), FreeKeysCodec.decode(null))
        assertEquals(emptyList<String>(), FreeKeysCodec.decode(""))
    }

    @Test
    fun roundTrips() {
        val keys = listOf("k1", "k2", "k3")
        assertEquals(keys, FreeKeysCodec.decode(FreeKeysCodec.encode(keys)))
    }

    @Test
    fun settingsNeverPrintKeys() {
        val text = FreeProviderSettings(apiKeys = listOf("secret-1", "secret-2"), model = "m").toString()
        assertFalse("secret" in text)
        assertEquals("FreeProviderSettings(apiKeys=2, model=m)", text)
    }
}
