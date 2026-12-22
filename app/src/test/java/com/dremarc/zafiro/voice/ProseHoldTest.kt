package com.dremarc.zafiro.voice

import com.dremarc.zafiro.voice.ProseHold.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProseHoldTest {
    @Test fun shortFragmentIsHeld() = assertEquals(Verdict.HOLD, ProseHold.decide("Hola, te cuento", false))

    @Test fun firstSentenceAloneIsHeld() = assertEquals(Verdict.HOLD, ProseHold.decide("Claro. ", false))

    @Test fun firstSentenceWithLookaheadIsReleased() =
        assertEquals(
            Verdict.RELEASE,
            ProseHold.decide("Lima es la capital del Perú. Está junto al océano Pacífico y tiene casi diez millones", false),
        )

    @Test fun releasedBeforeTheOldTwoHundredCharHold() {
        val text = "Lima es la capital del Perú. Está junto al océano Pacífico y tiene casi diez millones"
        assertTrue(text.length < 200)
        assertEquals(Verdict.RELEASE, ProseHold.decide(text, false))
    }

    @Test fun braceAnywhereWaits() {
        assertEquals(Verdict.WAIT, ProseHold.decide("Listo. {\"action\":\"open_app\"}", false))
        assertEquals(Verdict.WAIT, ProseHold.decide("Listo. Te lo abro ahora mismo y ya. Aquí va {", false))
        assertEquals(Verdict.WAIT, ProseHold.decide("Mira:\n```json\n", true))
    }

    @Test fun oddStartsFallBackToTheFullHold() {
        val text = "- Lima es la capital del Perú. Está junto al océano Pacífico y tiene casi diez millones"
        assertEquals(Verdict.HOLD, ProseHold.decide(text, false))
        assertEquals(Verdict.RELEASE, ProseHold.decide(text.repeat(3), false))
    }

    @Test fun finalAlwaysReleasesCleanText() = assertEquals(Verdict.RELEASE, ProseHold.decide("Sí.", true))

    @Test fun safeEndStopsAtBraceOrFence() {
        assertEquals(5, ProseHold.safeEnd("Hola {x", 0))
        assertEquals(3, ProseHold.safeEnd("Hi `x", 0))
        assertEquals(4, ProseHold.safeEnd("Hola", 0))
        assertFalse(ProseHold.hasStructure("Hola, qué tal"))
    }
}
