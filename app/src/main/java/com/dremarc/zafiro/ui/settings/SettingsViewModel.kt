package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.i18n.tr
import androidx.lifecycle.ViewModel
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.ui.common.UiEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.receiveAsFlow

/** Holds an editable copy of the settings; nothing is persisted until [save]. */
class SettingsViewModel(
    private val settings: SettingsRepository,
) : ViewModel() {

    /** Copia al abrir: lo que el usuario cambió aquí es la diferencia entre [editing] y esta copia. */
    private var base: AppSettings = settings.settings.value
    private val editing = MutableStateFlow(base)
    val draft: StateFlow<AppSettings> = editing.asStateFlow()

    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    fun edit(transform: (AppSettings) -> AppSettings) {
        editing.update(transform)
    }

    /** Tras restaurar una copia: evita que Guardar pise lo importado. */
    fun reload() {
        base = settings.settings.value
        editing.value = base
    }

    fun restoreDefaultPrompt() {
        editing.update { it.copy(systemPrompt = AppSettings.DEFAULT_SYSTEM_PROMPT) }
    }

    fun save() {
        // Lee lo último guardado: otras pantallas (chat, conexiones) pueden haber cambiado campos desde que se abrió.
        val result = applyEdits(base, editing.value, settings.settings.value)
        settings.save(result.settings)
        base = result.settings
        editing.value = result.settings
        result.notices.forEach { events.trySend(UiEvent.Message(it)) }
        events.trySend(UiEvent.Message(tr("Ajustes guardados")))
    }
}
