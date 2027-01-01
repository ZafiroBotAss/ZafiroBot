package com.dremarc.zafiro.ui.theme

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArenaContrastTest {

    private fun secondaryOn(background: Long) =
        Contrast.over(ArenaHex.INK, background, ArenaHex.TEXT_SECONDARY_ALPHA)

    @Test
    fun ratioOfBlackOnWhiteIs21() {
        assertEquals(21.0, Contrast.ratio(0xFF000000L, 0xFFFFFFFFL), 0.01)
        assertEquals(1.0, Contrast.ratio(ArenaHex.CARD, ArenaHex.CARD), 0.0001)
    }

    @Test
    fun primaryTextIsReadableOnEverySurface() {
        for (surface in listOf(ArenaHex.BACKGROUND, ArenaHex.CARD, ArenaHex.SAND)) {
            assertTrue(Contrast.ratio(ArenaHex.INK, surface) >= 7.0)
        }
    }

    @Test
    fun secondaryTextPassesAa() {
        for (surface in listOf(ArenaHex.BACKGROUND, ArenaHex.CARD, ArenaHex.SAND)) {
            assertTrue(Contrast.ratio(secondaryOn(surface), surface) >= 4.5)
        }
    }

    @Test
    fun whiteOnFilledAccentPassesAaButBrandAccentDoesNot() {
        assertTrue(Contrast.ratio(ArenaHex.ON_ACCENT, ArenaHex.ACCENT_FILLED) >= 4.5)
        assertFalse(Contrast.ratio(ArenaHex.ON_ACCENT, ArenaHex.ACCENT) >= 4.5)
        assertTrue(Contrast.ratio(ArenaHex.ON_ACCENT, ArenaHex.ACCENT) >= 3.0)
    }

    @Test
    fun accentTextPassesAaOnBackground() {
        assertTrue(Contrast.ratio(ArenaHex.ACCENT_TEXT, ArenaHex.BACKGROUND) >= 4.5)
    }

    @Test
    fun errorTextPassesAaOnBackground() {
        assertTrue(Contrast.ratio(ArenaHex.ERROR, ArenaHex.BACKGROUND) >= 4.5)
    }

    @Test
    fun blackSheetIsReadable() {
        for (surface in listOf(NightHex.SHEET, NightHex.FIELD, NightHex.FIELD_DEEP)) {
            assertTrue(Contrast.ratio(NightHex.INK, surface) >= 7.0)
            assertTrue(Contrast.ratio(NightHex.DIM, surface) >= 4.5)
            assertTrue(Contrast.ratio(NightHex.SAPPHIRE, surface) >= 4.5)
            assertTrue(Contrast.ratio(NightHex.ERROR, surface) >= 4.5)
        }
        assertTrue(Contrast.ratio(NightHex.SAPPHIRE, NightHex.SAPPHIRE_WASH) >= 4.5)
        assertTrue(Contrast.ratio(NightHex.ON_SAPPHIRE, NightHex.SAPPHIRE) >= 4.5)
    }

    @Test
    fun themeDefaultsToLight() {
        assertFalse(AppSettings().darkTheme)
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromDark(AppSettings().darkTheme))
    }

    @Test
    fun themeModeMapsBothWays() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromDark(true))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromDark(false))
        assertTrue(ThemeMode.DARK.isDark)
        assertFalse(ThemeMode.LIGHT.isDark)
    }
}
