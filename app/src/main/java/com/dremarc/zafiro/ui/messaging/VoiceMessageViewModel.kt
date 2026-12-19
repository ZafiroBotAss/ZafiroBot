package com.dremarc.zafiro.ui.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dremarc.zafiro.data.messaging.MessageSender
import com.dremarc.zafiro.data.messaging.TelegramConfig
import com.dremarc.zafiro.domain.messaging.FlowErrors
import com.dremarc.zafiro.domain.messaging.MessageCommandParser
import com.dremarc.zafiro.domain.messaging.MessageFlow
import com.dremarc.zafiro.domain.messaging.MessageState
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class VoiceMessageViewModel(
    private val sender: MessageSender,
    private val settings: SettingsRepository,
    private val undoMillis: Long = MessageFlow.UNDO_MILLIS,
) : ViewModel() {

    private val mutableState = MutableStateFlow<MessageState>(MessageState.Idle)
    val state: StateFlow<MessageState> = mutableState.asStateFlow()

    private val mutableText = MutableStateFlow("")
    val text: StateFlow<String> = mutableText.asStateFlow()

    private var pending: Job? = null

    fun onTextChange(value: String) {
        mutableText.value = value
        if (mutableState.value is MessageState.Sent || mutableState.value is MessageState.Error) dismiss()
    }

    fun onListeningStarted() {
        mutableState.update(MessageFlow::startListening)
    }

    fun onListeningStopped() {
        mutableState.update(MessageFlow::stopListening)
    }

    fun onSpeechFailure(message: String) {
        mutableState.update { if (MessageFlow.busy(it)) it else MessageState.Error(message) }
    }

    fun onPartialSpeech(value: String) {
        if (mutableState.value is MessageState.Listening) mutableText.value = value
    }

    fun onFinalSpeech(value: String) {
        if (mutableState.value !is MessageState.Listening) return
        mutableText.value = value
        mutableState.value = MessageState.Idle
        submit()
    }

    fun submit() {
        val config = TelegramConfig.from(settings.settings.value)
        if (!config.ready) {
            mutableState.update { if (MessageFlow.busy(it)) it else MessageState.Error(tr("Falta el token del bot de Telegram. Añádelo en Ajustes.")) }
            return
        }
        val parsed = MessageCommandParser(config.contacts, config.defaultChatId).parse(mutableText.value)
        val next = MessageFlow.submit(mutableState.value, parsed, errors)
        mutableState.value = next
        if (next is MessageState.PendingUndo) schedule()
    }

    fun undo() {
        pending?.cancel()
        pending = null
        mutableState.update(MessageFlow::undo)
    }

    fun dismiss() {
        mutableState.update(MessageFlow::dismiss)
    }

    private fun schedule() {
        pending?.cancel()
        pending = viewModelScope.launch {
            delay(undoMillis)
            val current = mutableState.value as? MessageState.PendingUndo ?: return@launch
            mutableState.value = MessageFlow.confirm(current)
            val result = sender.send(current.message.recipientId, current.message.text)
            mutableState.update { MessageFlow.finish(it, result, tr("No se pudo enviar el mensaje")) }
            if (result.isSuccess) mutableText.value = ""
        }
    }

    override fun onCleared() {
        pending?.cancel()
    }

    private val errors: FlowErrors get() = FlowErrors(
        empty = tr("Escribe o dicta un mensaje primero."),
        noDefaultRecipient = tr("Falta el chat de destino por defecto. Añádelo en Ajustes."),
        unknownRecipient = { name -> tr("No conozco a {0}. Añádelo a los contactos en Ajustes.", name) },
    )
}
