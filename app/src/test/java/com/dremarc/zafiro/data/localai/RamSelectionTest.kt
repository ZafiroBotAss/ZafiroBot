package com.dremarc.zafiro.data.localai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RamSelectionTest {
    private val apps = setOf("com.game.one", "com.video.two", "com.social.three")
    private val state = PhoneState(running = apps, foreground = emptySet(), audio = emptySet())

    private fun select(
        closable: Set<String> = apps,
        never: Set<String> = emptySet(),
        fixed: Set<String> = emptySet(),
        phone: PhoneState = state,
    ) = RamSelection.select(closable, never, fixed, phone)

    @Test
    fun nothingIsClosedByDefault() {
        assertEquals(emptyList<String>(), select(closable = emptySet()))
    }

    @Test
    fun neverListForegroundAndAudioWin() {
        assertEquals(
            emptyList<String>(),
            select(
                never = setOf("com.game.one"),
                phone = state.copy(foreground = setOf("com.video.two"), audio = setOf("com.social.three")),
            ),
        )
    }

    @Test
    fun onlyRunningListedAppsAreOffered() {
        assertEquals(
            listOf("com.game.one"),
            select(closable = setOf("com.game.one", "com.not.running"), phone = state.copy(running = state.running)),
        )
    }

    @Test
    fun fixedListIsNeverOffered() {
        val fixed = setOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "moe.shizuku.privileged.api",
            "com.google.android.deskclock", "com.miui.home.launcher", "com.example.keyboard", "com.android.mms",
        )
        assertEquals(emptyList<String>(), select(closable = fixed, phone = state.copy(running = fixed)))
        assertEquals(listOf("com.game.one", "com.video.two"), select(fixed = setOf("com.social.three")))
    }

    @Test
    fun unknownForegroundOrAudioClosesNothing() {
        assertEquals(emptyList<String>(), select(phone = state.copy(foreground = null)))
        assertEquals(emptyList<String>(), select(phone = state.copy(audio = null)))
    }

    @Test
    fun packageNamesAreValidated() {
        assertTrue(RamSelection.isValidPackage("com.game.one"))
        listOf("", "game", "com.a; rm -rf /", "com.a b", "-a.b", "com..a", "\$(id).a").forEach {
            assertFalse(it, RamSelection.isValidPackage(it))
        }
    }

    @Test
    fun memoryIsFreedOnlyWhenShort() {
        assertTrue(RamSelection.needsMemory(500, 1000))
        assertFalse(RamSelection.needsMemory(1000, 1000))
    }

    @Test
    fun parsesShellOutput() {
        assertEquals(setOf("com.game.one"), ShellOutput.running("NAME\nsystem_server\ncom.game.one:remote\n"))
        val top = "  topResumedActivity=ActivityRecord{1a u0 com.game.one/.Main t3}\n"
        assertEquals(setOf("com.game.one"), ShellOutput.foreground(top, "me.app"))
        val own = "  mResumedActivity: ActivityRecord{1a u0 me.app/.Panel t4}\n" +
            "  * Hist  #0: ActivityRecord{1a u0 me.app/.Panel t4}\n" +
            "  * Hist  #0: ActivityRecord{2b u0 com.video.two/.Main t3}\n"
        assertEquals(setOf("me.app", "com.video.two"), ShellOutput.foreground(own, "me.app"))
        assertNull(ShellOutput.foreground("", "me.app"))
        val audio = "  players:\n  AudioPlaybackConfiguration piid:1 u/pid:10123/55 state:started attr\n" +
            "  AudioPlaybackConfiguration piid:2 u/pid:10200/56 state:paused attr\n"
        assertEquals(setOf(10123), ShellOutput.audioUids(audio))
        assertNull(ShellOutput.audioUids(""))
    }
}
