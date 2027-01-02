package com.dremarc.zafiro.data.whatsapp

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationManagerCompat
import com.dremarc.zafiro.data.whatsapp.store.StoreInfo
import com.dremarc.zafiro.data.whatsapp.store.WhatsAppIngest
import com.dremarc.zafiro.data.whatsapp.store.WhatsAppMessageStore
import com.dremarc.zafiro.data.whatsapp.voice.WhatsAppLocalContext
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class WaState(
    val enabled: Boolean = false,
    val chats: List<WaChat> = emptyList(),
    /** Texto de respuesta por chat: escrito a mano o propuesto por Claude. */
    val drafts: Map<String, String> = emptyMap(),
    val drafting: String? = null,
    val summarizing: Boolean = false,
    val summary: String? = null,
    val message: String? = null,
    /** Mensajes entrantes guardados en el teléfono y desde cuándo (ver [WhatsAppMessageStore]). */
    val saved: StoreInfo = StoreInfo(0, null),
    /** La IA del teléfono (Qwen) puede leer los mensajes guardados. Apagado por defecto. */
    val localAi: Boolean = false,
)

/**
 * Mensajes de WhatsApp leídos de las notificaciones. Con el interruptor encendido, los mensajes entrantes
 * se guardan SOLO en el teléfono, cifrados ([store]); nunca se suben ni entran en copias. Van a Claude Code
 * (sin herramientas) solo cuando el usuario pulsa Resumir o Redactar, y a la IA del teléfono solo con
 * [setLocalAi]. Jamás a IAs de internet gratis. Enviar exige [send], que la pantalla llama tras confirmar.
 */
class WhatsAppController(
    private val context: Context,
    private val claudeCode: () -> AssistantRepository,
    val store: WhatsAppMessageStore = WhatsAppMessageStore.forContext(context),
) {
    private val prefs = context.getSharedPreferences("whatsapp", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val replies = ConcurrentHashMap<String, ReplyAction>()
    private var reload: (() -> Unit)? = null

    private val _state = MutableStateFlow(
        prefs.getBoolean(KEY_ENABLED, false).let { on -> WaState(enabled = on, localAi = on && prefs.getBoolean(KEY_LOCAL_AI, false)) },
    )
    val state: StateFlow<WaState> = _state.asStateFlow()

    fun hasAccess(): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) {
            replies.clear()
            // Sin interruptor no se guarda nada: se borra lo guardado y se apaga el permiso de la IA del teléfono.
            prefs.edit().putBoolean(KEY_LOCAL_AI, false).apply()
            store.clearAll()
        }
        _state.update { if (enabled) it.copy(enabled = true) else WaState() }
        if (enabled) refresh()
    }

    /** Vuelve a leer las notificaciones que siguen visibles. */
    fun refresh() {
        reload?.invoke()
    }

    internal fun connected(reload: (() -> Unit)?) {
        this.reload = reload
        if (_state.value.enabled) reload?.invoke()
    }

    internal fun received(chat: WaChat, reply: ReplyAction?) {
        if (!_state.value.enabled) return
        // Guardar sigue al interruptor: apagado no llega aquí. Solo entrantes; nunca se escribe en el registro.
        if (store.addAll(WhatsAppIngest.incoming(chat)) > 0) refreshSaved()
        if (reply == null) replies.remove(chat.id) else replies[chat.id] = reply
        _state.update { it.copy(chats = mergeChat(it.chats, chat)) }
    }

    /** La notificación ya no existe (leída o descartada): el chat deja de estar pendiente. */
    internal fun removed(id: String) {
        replies.remove(id)
        // El texto escrito se conserva: WhatsApp puede volver a publicar el mismo chat.
        _state.update { it.copy(chats = it.chats.filterNot { chat -> chat.id == id }) }
    }

    /** Tras leer las notificaciones activas: descarta los chats que ya no tienen ninguna. */
    internal fun sync(active: Set<String>) {
        replies.keys.retainAll(active)
        _state.update { it.copy(chats = retainChats(it.chats, active)) }
    }

    /** Vuelve a leer cuántos mensajes hay guardados. Puede tocar el disco: no llamar desde el hilo principal. */
    fun refreshSaved() {
        val info = store.info()
        _state.update { if (it.enabled) it.copy(saved = info) else it }
    }

    /** «Borrar mensajes guardados»: quita todo del teléfono. No toca los chats visibles de las notificaciones. */
    fun clearSaved() {
        store.clearAll()
        _state.update { it.copy(saved = StoreInfo(0, null)) }
    }

    /** Deja (o no) que la IA del teléfono lea los mensajes guardados. Solo con WhatsApp encendido. */
    fun setLocalAi(allowed: Boolean) {
        val on = allowed && _state.value.enabled
        prefs.edit().putBoolean(KEY_LOCAL_AI, on).apply()
        _state.update { it.copy(localAi = on) }
    }

    /**
     * Bloque `<datos_whatsapp>` para la IA del teléfono, o null. Solo si WhatsApp y el permiso están
     * encendidos y la pregunta es sobre mensajes. El llamador debe usarlo SOLO con el proveedor LOCAL.
     */
    fun localContext(question: String): String? {
        val current = _state.value
        if (!current.enabled || !current.localAi) return null
        return WhatsAppLocalContext.build(question, store, System.currentTimeMillis())
    }

    fun setDraft(id: String, text: String) = _state.update { it.copy(drafts = it.drafts + (id to text)) }

    fun clear() {
        replies.clear()
        _state.update { WaState(enabled = it.enabled) }
    }

    /** Propone una respuesta; el texto ya escrito se toma como intención. No envía nada. */
    fun draft(id: String) {
        val current = _state.value
        val chat = current.chats.firstOrNull { it.id == id } ?: return
        if (current.drafting != null) return
        val intention = current.drafts[id].orEmpty()
        _state.update { it.copy(drafting = id, message = null) }
        scope.launch {
            val result = ask(draftPrompt(), draftRequest(chat, intention))
            _state.update { state ->
                if (state.chats.none { it.id == id }) return@update state.copy(drafting = null)
                result.fold(
                    onSuccess = { state.copy(drafting = null, drafts = state.drafts + (id to it)) },
                    onFailure = { state.copy(drafting = null, message = it.message) },
                )
            }
        }
    }

    fun summarize() {
        val current = _state.value
        if (current.summarizing || current.chats.isEmpty()) return
        _state.update { it.copy(summarizing = true, message = null) }
        scope.launch {
            val result = ask(summaryPrompt(I18n.language), summaryRequest(current.chats))
            _state.update { state ->
                if (!state.enabled) return@update state.copy(summarizing = false)
                state.copy(summarizing = false, summary = result.getOrNull(), message = result.exceptionOrNull()?.message)
            }
        }
    }

    /** Envía [text] con la respuesta rápida de la notificación. Solo tras confirmación del usuario. */
    fun send(id: String, text: String): Boolean {
        val reply = replies[id]
        val body = text.trim()
        if (body.isEmpty()) return false
        val sent = reply != null && try {
            val intent = Intent()
            val results = Bundle().apply { putCharSequence(reply.input.resultKey, body) }
            RemoteInput.addResultsToIntent(reply.action.remoteInputs, intent, results)
            reply.action.actionIntent.send(context, 0, intent)
            true
        } catch (e: PendingIntent.CanceledException) {
            false
        }
        _state.update { state ->
            val chat = state.chats.firstOrNull { it.id == id }
            if (!sent || chat == null) {
                state.copy(message = tr("No se pudo enviar: abre el chat en WhatsApp."))
            } else {
                state.copy(
                    chats = appendOwn(state.chats, id, body, System.currentTimeMillis()),
                    drafts = state.drafts - id,
                    message = tr("Respuesta pasada a WhatsApp para {0}. Confirma allí que salió.", chat.title),
                )
            }
        }
        return sent
    }

    private suspend fun ask(prompt: String, text: String): Result<String> = try {
        // Sin Google ni búsqueda web: Claude Code corre sin ninguna herramienta.
        val settings = AppSettings(model = MODEL, systemPrompt = prompt)
        val answer = StringBuilder()
        claudeCode().streamReply(settings, emptyList(), text, emptyList())
            .collect { if (it is StreamEvent.TextDelta) answer.append(it.text) }
        val clean = answer.toString().trim()
        if (clean.isEmpty()) Result.failure(IllegalStateException(tr("Claude no devolvió texto.")))
        else Result.success(clean)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ChatException) {
        Result.failure(IllegalStateException(e.error.userMessage))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(tr("No se pudo consultar a Claude: {0}", e.message)))
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_LOCAL_AI = "local_ai_reads_saved"
        const val MODEL = "claude-haiku-5-5"
    }
}
