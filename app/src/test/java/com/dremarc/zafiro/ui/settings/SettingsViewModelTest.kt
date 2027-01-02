package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.ui.common.UiEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsViewModelTest {
    private class FakeRepo(initial: AppSettings) : SettingsRepository {
        val state = MutableStateFlow(initial)
        override val settings: StateFlow<AppSettings> = state
        override fun save(settings: AppSettings) { state.value = settings }
    }

    private fun messages(vm: SettingsViewModel, count: Int): List<String> = runBlocking {
        val out = mutableListOf<String>()
        repeat(count) { out += (vm.uiEvents.first() as UiEvent.Message).text }
        out
    }

    @Test
    fun saveKeepsFieldsChangedElsewhereAfterOpen() {
        val repo = FakeRepo(AppSettings())
        val vm = SettingsViewModel(repo)
        // Otra pantalla enciende Mi Google y cambia el motor mientras Ajustes está abierto.
        repo.state.value = repo.state.value.copy(googleEnabled = true, engine = "groq", extensionsEnabled = false)
        vm.edit { it.copy(model = "claude-haiku-5-5") }
        vm.save()
        val saved = repo.state.value
        assertTrue(saved.googleEnabled)
        assertEquals("groq", saved.engine)
        assertEquals("claude-haiku-5-5", saved.model)
    }

    @Test
    fun onlyEditedFieldsChange() {
        val repo = FakeRepo(AppSettings(darkTheme = false, webSearchEnabled = true))
        val vm = SettingsViewModel(repo)
        repo.state.value = repo.state.value.copy(webSearchEnabled = false, telegramToken = "t")
        vm.edit { it.copy(darkTheme = true) }
        vm.save()
        assertEquals(AppSettings(darkTheme = true, webSearchEnabled = false, telegramToken = "t"), repo.state.value)
    }

    @Test
    fun secondSaveDoesNotRevertLaterChanges() {
        val repo = FakeRepo(AppSettings())
        val vm = SettingsViewModel(repo)
        vm.edit { it.copy(darkTheme = true) }
        vm.save()
        repo.state.value = repo.state.value.copy(googleEnabled = true)
        vm.edit { it.copy(model = "x") }
        vm.save()
        assertTrue(repo.state.value.googleEnabled)
        assertTrue(repo.state.value.darkTheme)
        assertEquals("x", repo.state.value.model)
    }

    @Test
    fun enablingWebSearchTurnsGoogleOffAndSaysSo() {
        val repo = FakeRepo(AppSettings(googleEnabled = true))
        val vm = SettingsViewModel(repo)
        vm.edit { it.copy(webSearchEnabled = true) }
        vm.save()
        assertTrue(repo.state.value.webSearchEnabled)
        assertFalse(repo.state.value.googleEnabled)
        val msgs = messages(vm, 2)
        assertTrue(msgs[0].contains("Mi Google se apagó"))
        assertTrue(msgs[0].contains("Búsqueda web activada"))
    }

    @Test
    fun enablingGoogleNamesWhatItTurnedOff() {
        val result = applyEdits(
            AppSettings(),
            AppSettings(googleEnabled = true),
            AppSettings(webSearchEnabled = true, extensionsEnabled = true),
        )
        assertTrue(result.settings.googleEnabled)
        assertFalse(result.settings.webSearchEnabled)
        assertFalse(result.settings.extensionsEnabled)
        assertEquals(1, result.notices.size)
        assertTrue(result.notices[0].contains("la búsqueda web y las Extensiones"))
    }

    @Test
    fun noNoticeWhenNothingWasTurnedOff() {
        assertTrue(applyEdits(AppSettings(), AppSettings(webSearchEnabled = true), AppSettings()).notices.isEmpty())
    }

    @Test
    fun webSubtitleWarnsBeforehand() {
        assertTrue(com.dremarc.zafiro.domain.routing.FeatureExclusions.webSearchSubtitle().contains("Mi Google"))
    }
}
