package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAccessTest {

    private val pkg = "com.dremarc.grokbot"
    private val service = ZafiroVoiceInteractionService::class.java.name

    @Test
    fun tileUnlocksFirstOnlyWithSecureLock() {
        assertEquals(QuickAccess.TileLaunch.UNLOCK_THEN_OPEN, QuickAccess.tileLaunch(isLocked = true, isSecure = true))
        assertEquals(QuickAccess.TileLaunch.OPEN, QuickAccess.tileLaunch(isLocked = true, isSecure = false))
        assertEquals(QuickAccess.TileLaunch.OPEN, QuickAccess.tileLaunch(isLocked = false, isSecure = true))
        assertEquals(QuickAccess.TileLaunch.OPEN, QuickAccess.tileLaunch(isLocked = false, isSecure = false))
    }

    @Test
    fun recognizesOwnAssistantSetting() {
        assertTrue(QuickAccess.isOwnAssistant("$pkg/$service", pkg))
        assertTrue(QuickAccess.isOwnAssistant("  $pkg/$service ", pkg))
        assertTrue(QuickAccess.isOwnAssistant("COM.DREMARC.GROKBOT/$service", pkg))
    }

    @Test
    fun rejectsOtherAssistants() {
        assertFalse(QuickAccess.isOwnAssistant(null, pkg))
        assertFalse(QuickAccess.isOwnAssistant("", pkg))
        assertFalse(QuickAccess.isOwnAssistant("com.google.android.googlequicksearchbox/com.google.android.voiceinteraction.GsaVoiceInteractionService", pkg))
        // Misma clase pero otro paquete (por ejemplo la copia de pruebas con sufijo).
        assertFalse(QuickAccess.isOwnAssistant("$pkg.test/$service", pkg))
        assertFalse(QuickAccess.isOwnAssistant("$pkg/com.dremarc.zafiro.system.OtroServicio", pkg))
    }

    @Test
    fun parsesShortAndFullComponentNames() {
        assertEquals("a.b" to "a.b.C", ComponentNameParts.parse("a.b/.C"))
        assertEquals("a.b" to "x.y.C", ComponentNameParts.parse("a.b/x.y.C"))
        assertNull(ComponentNameParts.parse("sin-barra"))
        assertNull(ComponentNameParts.parse("/solo.clase"))
        assertNull(ComponentNameParts.parse("solo.paquete/"))
    }

    @Test
    fun askToAddTileOnlyFromAndroid13() {
        assertFalse(QuickAccess.canAskToAddTile(32))
        assertTrue(QuickAccess.canAskToAddTile(33))
        assertTrue(QuickAccess.canAskToAddTile(35))
    }
}
