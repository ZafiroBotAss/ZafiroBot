package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class NearFieldGateTest {
    private val frameMs = 20
    private val samples = 16_000 * frameMs / 1000
    private val random = Random(7)
    private var phase = 0.0

    /** Un trozo de 20 ms: tono de 220 Hz de amplitud [tone] más ruido blanco de amplitud [noise]. */
    private fun frame(tone: Double, noise: Double = 0.0): ShortArray = ShortArray(samples) {
        phase += 2 * PI * 220 / 16_000
        val v = tone * sin(phase) + noise * (random.nextDouble() * 2 - 1)
        (v.coerceIn(-1.0, 1.0) * 32767).toInt().toShort()
    }

    private fun NearFieldGate.feed(ms: Int, tone: Double, noise: Double = 0.0002): List<NearFieldGate.Event> =
        (0 until ms / frameMs).map { offer(BargeInGate.levelDb(frame(tone, noise)), frameMs) }
            .filter { it != NearFieldGate.Event.NONE }

    private val near = 0.08
    /** La misma voz a unos 2 m: 15 dB más baja. */
    private val far = near / 5.62

    @Test
    fun silenceNeverStarts() {
        val gate = NearFieldGate(ListenDistance.NEAR)
        assertTrue(gate.feed(5_000, 0.0).isEmpty())
        assertFalse(gate.speaking)
    }

    @Test
    fun nearSpeechStartsAndEndsAfterHangover() {
        val gate = NearFieldGate(ListenDistance.NEAR)
        gate.feed(1_000, 0.0)
        assertEquals(listOf(NearFieldGate.Event.START), gate.feed(1_000, near))
        // Una pausa normal de medio segundo no corta.
        assertTrue(gate.feed(500, 0.0).isEmpty())
        assertTrue(gate.feed(800, near).isEmpty())
        assertTrue(gate.speaking)
        assertEquals(listOf(NearFieldGate.Event.END), gate.feed(1_000, 0.0))
    }

    @Test
    fun farVoiceIsIgnoredWhenNearButHeardWhenFar() {
        val nearGate = NearFieldGate(ListenDistance.NEAR)
        nearGate.feed(1_000, 0.0)
        assertTrue("una voz a 2 m no pasa con Cerca", nearGate.feed(3_000, far).isEmpty())
        val farGate = NearFieldGate(ListenDistance.FAR)
        farGate.feed(1_000, 0.0)
        assertEquals(listOf(NearFieldGate.Event.START), farGate.feed(3_000, far).take(1))
    }

    @Test
    fun shortBurstsAndClicksDoNotStart() {
        val gate = NearFieldGate(ListenDistance.NEAR)
        gate.feed(1_000, 0.0)
        repeat(5) {
            assertTrue(gate.feed(60, 0.5).isEmpty())
            gate.feed(400, 0.0)
        }
        assertTrue("menos del mínimo de voz", gate.feed(200, near).isEmpty())
        assertFalse(gate.speaking)
    }

    @Test
    fun steadyNoiseRaisesTheFloorAndStopsCounting() {
        val gate = NearFieldGate(ListenDistance.NEAR)
        gate.feed(1_000, 0.0)
        val before = gate.floorDb
        gate.feed(30_000, 0.0, noise = 0.05)
        assertTrue("el fondo sube con un ruido fijo", gate.floorDb > before + 20f)
        assertFalse("el ruido fijo no queda como voz", gate.speaking)
        assertTrue(gate.feed(2_000, 0.0, noise = 0.05).isEmpty())
    }

    @Test
    fun calibrationMovesTheThreshold() {
        assertEquals(-38f, ListenDistance.NEAR.minDb(null))
        assertEquals(-34f, ListenDistance.NEAR.minDb(-25f))
        assertEquals(-54f, ListenDistance.FAR.minDb(-25f))
    }

    @Test
    fun calibrateFindsTheVoiceLevel() {
        assertNull(NearFieldGate.calibrate(FloatArray(100) { -70f }))
        val levels = FloatArray(150) { if (it % 3 == 0) -70f else -25f + (it % 5) }
        val level = NearFieldGate.calibrate(levels)
        assertNotNull(level)
        assertTrue(level!! in -25f..-21f)
    }
}
