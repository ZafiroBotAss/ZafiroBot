package com.dremarc.zafiro.ui.welcome

import com.dremarc.zafiro.domain.welcome.WelcomeState
import com.dremarc.zafiro.domain.welcome.WelcomeStep
import com.dremarc.zafiro.domain.welcome.WelcomeTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeLogicTest {
    @Test
    fun youTubeInstalledKeepsTheDefaultPhrase() {
        assertEquals("abre YouTube", typeAppPhrase(listOf("Chrome", "youtube", "Reloj")))
        assertEquals(WelcomeTexts.PHRASE_TYPE_APP, typeAppPhrase(listOf("YouTube")))
    }

    @Test
    fun withoutYouTubeItSuggestsAKnownInstalledApp() {
        assertEquals("abre Calculadora", typeAppPhrase(listOf("Zeta", "Calculadora", "Mapas")))
        assertEquals("abre Chrome", typeAppPhrase(listOf("Calculadora", "Chrome")))
    }

    @Test
    fun withoutKnownAppsItTakesTheFirstShortName() {
        assertEquals("abre Zeta", typeAppPhrase(listOf("  ", "Una aplicación con un nombre larguísimo de verdad", "Zeta")))
    }

    @Test
    fun noAppsFallsBackToTheDefaultPhrase() {
        assertEquals(WelcomeTexts.PHRASE_TYPE_APP, typeAppPhrase(emptyList()))
        assertEquals(WelcomeTexts.PHRASE_TYPE_APP, typeAppPhrase(listOf("", " ")))
    }

    @Test
    fun notificationPermissionIsOnlyAskedOnAndroid13WithoutIt() {
        assertTrue(needsNotificationPermission(33, granted = false))
        assertTrue(needsNotificationPermission(35, granted = false))
        assertFalse(needsNotificationPermission(33, granted = true))
        assertFalse(needsNotificationPermission(32, granted = false))
    }

    @Test
    fun onlySpokenStepsHaveAVoiceHint() {
        assertEquals(WelcomeTexts.PHRASE_SPEAK, voiceHintKey(WelcomeStep.SPEAK))
        assertEquals(WelcomeTexts.PHRASE_REMINDER, voiceHintKey(WelcomeStep.REMINDER))
        assertNull(voiceHintKey(WelcomeStep.RADAR))
        assertNull(voiceHintKey(WelcomeStep.TYPE_APP))
        assertNull(voiceHintKey(null))
    }

    @Test
    fun guideRowsFollowTheStateInOrder() {
        val state = WelcomeState(welcomeSeen = true, listShown = true).complete(WelcomeStep.SPEAK)
        val rows = guideRows(state)
        assertEquals(WelcomeStep.entries.toList(), rows.map { it.step })
        assertEquals(listOf(false, true, false, false), rows.map { it.done })
    }

    @Test
    fun guideRowsShowSkippedAndFailuresOnlyForOpenSteps() {
        val state = WelcomeState(welcomeSeen = true, listShown = true).complete(WelcomeStep.SPEAK).skip(WelcomeStep.REMINDER)
        val failures = WelcomeStep.entries.associateWith { com.dremarc.zafiro.domain.welcome.WelcomeFailure(it, WelcomeTexts.FAIL_GENERIC) }
        val rows = guideRows(state, failures)
        assertEquals(listOf(false, true, false, false), rows.map { it.done })
        assertEquals(listOf(false, false, true, false), rows.map { it.skipped })
        assertEquals(listOf(WelcomeTexts.FAIL_GENERIC, null, null, WelcomeTexts.FAIL_GENERIC), rows.map { it.failure })
        assertEquals(listOf(true, false, false, true), rows.map { it.canSkip })
    }

    @Test
    fun ownAppIsNeverSuggested() {
        assertEquals("abre Zeta", typeAppPhrase(listOf("Zafiro", "Zeta")))
    }
}
