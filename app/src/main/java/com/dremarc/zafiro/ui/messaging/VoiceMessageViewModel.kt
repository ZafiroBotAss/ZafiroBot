package com.dremarc.zafiro.ui.messaging

import androidx.lifecycle.ViewModel
import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.agent.ActionRisk
import com.dremarc.zafiro.agent.AgentAction
import com.dremarc.zafiro.agent.ApprovalReason
import com.dremarc.zafiro.agent.ConnectionLevel
import com.dremarc.zafiro.agent.GateResult
import com.dremarc.zafiro.agent.InMemoryAuditLog
import com.dremarc.zafiro.agent.InMemoryLedgerStore
import com.dremarc.zafiro.agent.OnceLedger
import com.dremarc.zafiro.agent.RunMode
import com.dremarc.zafiro.data.messaging.MessageSendException
import com.dremarc.zafiro.data.messaging.MessageSender
import com.dremarc.zafiro.data.messaging.TelegramConfig
import com.dremarc.zafiro.domain.messaging.FlowErrors
import com.dremarc.zafiro.domain.messaging.MessageCommandParser
import com.dremarc.zafiro.domain.messaging.MessageFlow
import com.dremarc.zafiro.domain.messaging.MessageState
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
    private val gate: ActionGate = ActionGate(OnceLedger(InMemoryLedgerStore()), InMemoryAuditLog()),
    private val sendScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val onOrphanResult: (String) -> Unit = {},
    private val learn: (dictated: String, edited: String) -> Unit = { _, _ -> },
) : ViewModel() {

    private val mutableState = MutableStateFlow<MessageState>(MessageState.Idle)
    val state: StateFlow<MessageState> = mutableState.asStateFlow()

    private val mutableText = MutableStateFlow("")
    val text: StateFlow<String> = mutableText.asStateFlow()

    private var pending: Job? = null

    /** Último texto dictado: si el usuario lo corrige antes de enviar, se aprende la corrección. */
    private var dictated: String? = null

    @Volatile
    private var released = false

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
        dictated = value
        mutableState.value = MessageState.Idle
        submit()
    }

    fun submit() {
        val config = TelegramConfig.from(settings.settings.value)
        if (!config.ready) {
            mutableState.update { if (MessageFlow.busy(it)) it else MessageState.Error(tr("Falta el token del bot de Telegram. Añádelo en Ajustes.")) }
            return
        }
        dictated?.let { heard ->
            if (heard != mutableText.value) {
                learn(heard, mutableText.value)
                dictated = null
            }
        }
        val parsed = MessageCommandParser(config.contacts, config.defaultChatId).parse(mutableText.value)
        val before = mutableState.value
        val next = MessageFlow.submit(before, parsed, errors)
        mutableState.value = next
        if (next is MessageState.PendingUndo && !MessageFlow.busy(before)) schedule()
    }

    fun undo() {
        if (mutableState.value !is MessageState.PendingUndo) return
        pending?.cancel()
        pending = null
        mutableState.update(MessageFlow::undo)
    }

    fun dismiss() {
        mutableState.update(MessageFlow::dismiss)
    }

    private fun schedule() {
        pending?.cancel()
        pending = sendScope.launch {
            delay(undoMillis)
            val current = mutableState.value as? MessageState.PendingUndo ?: return@launch
            mutableState.value = MessageFlow.confirm(current)
            val message = current.message
            val action = AgentAction(
                name = "telegram.send",
                args = mapOf("chat" to message.recipientId, "text" to message.text),
                risk = ActionRisk.OUTWARD_MESSAGE,
                summary = "Telegram a ${message.recipientName ?: "chat"}, ${message.text.length} caracteres",
                scope = message.recipientId,
                dedupeWindowMillis = DEDUPE_MILLIS,
            )
            val gated = gate.run(
                action = action,
                level = ConnectionLevel.SAFE,
                mode = RunMode.GATED,
                approve = { request -> request.reason == ApprovalReason.POLICY },
                block = { sender.send(message.recipientId, message.text).getOrThrow() },
            )
            val result = when (gated) {
                is GateResult.Executed -> Result.success(Unit)
                is GateResult.Duplicate ->
                    if (gated.entry.status == com.dremarc.zafiro.agent.LedgerStatus.DONE) Result.success(Unit)
                    else Result.failure(MessageSendException(tr("Este mensaje ya se está enviando.")))
                is GateResult.Denied -> Result.failure(MessageSendException(tr("Envío bloqueado por la política de seguridad.")))
                is GateResult.Rejected -> Result.failure(
                    MessageSendException(
                        if (gated.reason == ApprovalReason.UNKNOWN_PREVIOUS) tr("El envío anterior quedó sin confirmar. Revisa Telegram antes de reenviar.")
                        else tr("Envío bloqueado por la política de seguridad."),
                    ),
                )
                is GateResult.Failed -> Result.failure(gated.error)
            }
            val fallback = tr("No se pudo enviar el mensaje")
            mutableState.update { MessageFlow.finish(it, result, fallback) }
            if (result.isSuccess) mutableText.value = ""
            if (released) {
                onOrphanResult(
                    result.fold(
                        onSuccess = { tr("Mensaje enviado a {0}.", message.recipientName ?: tr("el chat por defecto")) },
                        onFailure = { it.message?.takeIf(String::isNotBlank) ?: fallback },
                    ),
                )
            }
        }
    }

    internal fun release() {
        released = true
    }

    override fun onCleared() {
        release()
    }

    private companion object {
        const val DEDUPE_MILLIS = 15_000L
    }

    private val errors: FlowErrors get() = FlowErrors(
        empty = tr("Escribe o dicta un mensaje primero."),
        noDefaultRecipient = tr("Falta el chat de destino por defecto. Añádelo en Ajustes."),
        unknownRecipient = { name -> tr("No conozco a {0}. Añádelo a los contactos en Ajustes.", name) },
    )
}
