package com.dremarc.zafiro.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeConfidenceTest {
    private fun single(conf: String) =
        """{"result":[{"conf":$conf,"end":1.2,"start":0.6,"word":"zafiro"}],"text":"zafiro"}"""

    @Test
    fun parsesSingleWord() {
        assertEquals(WakeConf.Value(0.97f), WakeConfidence.parse(single("0.97")))
    }

    @Test
    fun multiWordUsesTheKeywordConfidence() {
        val raw = """{"result":[{"conf":0.40,"word":"oye"},{"conf":0.93,"word":"zafiro"}],"text":"oye zafiro"}"""
        assertEquals(WakeConf.Value(0.93f), WakeConfidence.parse(raw))
    }

    @Test
    fun missingConfField() {
        assertEquals(WakeConf.Missing, WakeConfidence.parse("""{"text":"zafiro"}"""))
        assertEquals(WakeConf.Missing, WakeConfidence.parse("""{"partial":"zafiro"}"""))
        assertEquals(WakeConf.Missing, WakeConfidence.parse("""{"result":[{"word":"zafiro"}],"text":"zafiro"}"""))
    }

    @Test
    fun malformedJson() {
        assertEquals(WakeConf.Malformed, WakeConfidence.parse("{no es json"))
        assertEquals(WakeConf.Malformed, WakeConfidence.parse(null))
        assertEquals(WakeConf.Malformed, WakeConfidence.parse(""))
        assertEquals(WakeConf.Malformed, WakeConfidence.parse("[1,2]"))
    }

    @Test
    fun mediaIsStricter() {
        assertTrue(WakeConfidence.MIN_WITH_MEDIA > WakeConfidence.MIN_WITHOUT_MEDIA)
        val c = WakeConf.Value(0.80f)
        assertTrue(WakeConfidence.verdict(c, media = false).accepted)
        assertFalse(WakeConfidence.verdict(c, media = true).accepted)
        assertTrue(WakeConfidence.verdict(WakeConf.Value(0.95f), media = true).accepted)
        assertFalse(WakeConfidence.verdict(WakeConf.Value(0.50f), media = false).accepted)
    }

    @Test
    fun missingRejectedWithMediaOnly() {
        assertFalse(WakeConfidence.verdict(WakeConf.Missing, media = true).accepted)
        assertTrue(WakeConfidence.verdict(WakeConf.Missing, media = false).accepted)
    }

    @Test
    fun malformedAlwaysRejected() {
        assertFalse(WakeConfidence.verdict(WakeConf.Malformed, media = true).accepted)
        assertFalse(WakeConfidence.verdict(WakeConf.Malformed, media = false).accepted)
    }

    @Test
    fun logLineHasNoTranscript() {
        val v = WakeConfidence.verdict(WakeConfidence.parse(single("0.97")), media = true)
        val line = WakeConfidence.logLine(v.conf, true, v.accepted, v.reason)
        assertEquals("gatillo conf=0.97 medios=true aceptado=true motivo=confianza_ok", line)
        assertFalse(line.contains("zafiro"))
    }
}
