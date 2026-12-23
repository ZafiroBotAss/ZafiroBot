package com.dremarc.zafiro.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCatalogTest {

    private val legacy = setOf(
        "CONNECTIONS", "CLAUDE", "MODEL", "FREE_AI", "BACKGROUND", "APP_CONTROL", "ABOUT", "APPEARANCE",
        "MESSAGES", "EXTENSIONS", "MODS", "LANGUAGE", "BACKUP", "AI_CONTEXT", "PENDING", "MEMORY", "STORAGE",
        "DARK_THEME",
        "VOICE_OUTPUT", "VOICE_STYLE", "SPEECH_ENGINE", "TRANSCRIPT", "BARGE_IN", "LISTEN_DISTANCE", "WAKE_WORD",
        "MIC_PERMISSION", "ACCESSIBILITY_PERMISSION", "NOTIFICATION_ACCESS", "DEFAULT_ASSISTANT", "OVERLAY_ORB",
        "QUICK_ACCESS", "BRIDGE",
    )

    private val placed = SETTINGS_CATALOG.values.flatMap { it.all }

    @Test
    fun everyItemAppearsExactlyOnce() {
        assertEquals(placed.size, placed.toSet().size)
        assertEquals(SettingsItem.entries.toSet(), placed.toSet())
    }

    @Test
    fun noLegacySettingIsLost() {
        val names = placed.map { it.name }.toSet()
        assertEquals(emptySet<String>(), legacy - names)
        assertEquals(setOf("CLOUD_PRIVACY", "PHONE_AI"), names - legacy)
    }

    @Test
    fun categoriesStaySmall() {
        assertTrue(SETTINGS_CATALOG.size <= 6)
        assertEquals(SettingsCategory.entries.toSet(), SETTINGS_CATALOG.keys)
        SETTINGS_CATALOG.forEach { (category, layout) ->
            assertTrue("$category", layout.primary.isNotEmpty())
            assertTrue("$category", layout.primary.size <= MAX_PRIMARY)
        }
    }

    @Test
    fun safetyControlsLiveUnderPrivacyAsPrimary() {
        val privacy = SETTINGS_CATALOG.getValue(SettingsCategory.PRIVACY).primary
        assertTrue(SettingsItem.CLOUD_PRIVACY in privacy)
        assertTrue(SettingsItem.APP_CONTROL in privacy)
        assertTrue(SettingsItem.AI_CONTEXT in privacy)
        assertEquals(ItemPlace(SettingsCategory.CONNECTIONS, true), placeOf(SettingsItem.BRIDGE))
    }

    @Test
    fun primaryLabelsAvoidJargon() {
        val jargon = listOf("vosk", "tts", "stt", "aec")
        SETTINGS_CATALOG.values.flatMap { it.primary }.forEach { item ->
            val label = foldForSearch(item.title + " " + item.summary)
            jargon.forEach { word -> assertFalse("$item: $word", Regex("\\b$word\\b").containsMatchIn(label)) }
        }
        SettingsCategory.entries.forEach { category ->
            val label = foldForSearch(category.title + " " + category.summary)
            jargon.forEach { word -> assertFalse("$category: $word", Regex("\\b$word\\b").containsMatchIn(label)) }
        }
    }

    @Test
    fun searchFindsByTitleKeywordAndTranslation() {
        assertEquals(listOf(SettingsItem.SPEECH_ENGINE, SettingsItem.WAKE_WORD), searchSettings("Vosk") { it })
        assertTrue(SettingsItem.MIC_PERMISSION in searchSettings("microfono") { it })
        assertEquals(listOf(SettingsItem.DARK_THEME), searchSettings("dark") { if (it == "Tema oscuro") "Dark theme" else it })
        assertEquals(emptyList<SettingsItem>(), searchSettings("   ") { it })
    }

    private val base = SetupState(
        microphone = false,
        assistant = false,
        overlay = false,
        offlineVoiceNeeded = false,
        offlineVoiceReady = false,
        appControlInUse = false,
        accessibility = false,
    )

    @Test
    fun checklistShowsOnlyBasicsWhenOptionalFeaturesAreUnused() {
        val list = setupChecklist(base)
        assertEquals(listOf(SetupStep.MICROPHONE, SetupStep.ASSISTANT, SetupStep.OVERLAY), list.map { it.step })
        assertTrue(list.none { it.done })
    }

    @Test
    fun checklistAddsOptionalStepsWhenUsed() {
        val list = setupChecklist(base.copy(offlineVoiceNeeded = true, appControlInUse = true, accessibility = true, microphone = true))
        assertEquals(SetupStep.entries.toList(), list.map { it.step })
        assertEquals(listOf(true, false, false, false, true), list.map { it.done })
        assertTrue(list.size <= 5)
    }

    @Test
    fun checklistIsDoneWhenEverythingIsGranted() {
        val all = SetupState(true, true, true, true, true, true, true)
        assertTrue(setupChecklist(all).all { it.done })
    }
}
