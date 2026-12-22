package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundHealthTest {
    private val ok = BackgroundChecks(
        batteryUnrestricted = true, exactAlarms = true, notifications = true,
        accessibility = true, assistant = true, xiaomi = false,
    )

    @Test
    fun nothingPendingWhenAllChecksPass() {
        assertEquals(emptyList<BackgroundFix>(), BackgroundHealth.pending(ok))
    }

    @Test
    fun xiaomiAlwaysOffersAutostartBecauseItCannotBeRead() {
        assertEquals(listOf(BackgroundFix.AUTOSTART), BackgroundHealth.pending(ok.copy(xiaomi = true)))
    }

    @Test
    fun pendingIsOrderedByImportance() {
        val all = BackgroundChecks(false, false, false, false, false, true)
        assertEquals(
            listOf(
                BackgroundFix.NOTIFICATIONS, BackgroundFix.BATTERY, BackgroundFix.AUTOSTART,
                BackgroundFix.EXACT_ALARMS, BackgroundFix.ACCESSIBILITY, BackgroundFix.ASSISTANT,
            ),
            BackgroundHealth.pending(all),
        )
    }

    @Test
    fun detectsXiaomiBrands() {
        assertTrue(BackgroundHealth.isXiaomi("Xiaomi", "Redmi"))
        assertTrue(BackgroundHealth.isXiaomi("unknown", "POCO"))
        assertFalse(BackgroundHealth.isXiaomi("samsung", "samsung"))
        assertFalse(BackgroundHealth.isXiaomi(null, null))
    }

    @Test
    fun agoIsHonestAboutNeverAndRanges() {
        val now = 10L * 24 * 3_600_000
        assertEquals("nunca", BackgroundHealth.ago(0, now))
        assertEquals("hace menos de un minuto", BackgroundHealth.ago(now - 30_000, now))
        assertEquals("hace 5 min", BackgroundHealth.ago(now - 5 * 60_000, now))
        assertEquals("hace 3 h", BackgroundHealth.ago(now - 3 * 3_600_000, now))
        assertEquals("hace 3 días", BackgroundHealth.ago(now - 3 * 24 * 3_600_000, now))
        // Reloj atrasado: no da tiempos negativos.
        assertEquals("hace menos de un minuto", BackgroundHealth.ago(now + 60_000, now))
    }

    @Test
    fun recordsAtMostEveryTenMinutes() {
        assertTrue(BackgroundHealth.shouldRecord(0, 1_000))
        assertFalse(BackgroundHealth.shouldRecord(1_000, 1_000 + 60_000))
        assertTrue(BackgroundHealth.shouldRecord(1_000, 1_000 + BackgroundHealth.MIN_GAP_MS))
        // Si el reloj vuelve atrás se corrige enseguida.
        assertTrue(BackgroundHealth.shouldRecord(5_000_000, 1_000))
    }
}
