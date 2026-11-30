package com.dremarc.zafiro.data.usage

import android.content.Context
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.PlanLimit
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.model.TokenUsage
import com.dremarc.zafiro.domain.repository.AssistantRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Registro de consumo de esta app. */
interface UsageLog {
    val data: StateFlow<UsageData>
    fun record(usage: TokenUsage, messageId: Long?)
    fun updateLimits(limits: List<PlanLimit>)
    fun clear()
}

/** Se guarda en el teléfono: solo cifras, nunca el texto de los mensajes. */
class UsageStore(context: Context) : UsageLog {
    private val prefs = context.getSharedPreferences("usage", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(load())
    override val data: StateFlow<UsageData> = state.asStateFlow()

    override fun record(usage: TokenUsage, messageId: Long?) =
        save { it.add(usage.toRecord(messageId, System.currentTimeMillis())) }

    override fun updateLimits(limits: List<PlanLimit>) =
        save { it.withLimits(limits, System.currentTimeMillis()) }

    override fun clear() = save { UsageData() }

    private fun load(): UsageData =
        prefs.getString(KEY, null)?.let { runCatching { json.decodeFromString<UsageData>(it) }.getOrNull() }
            ?: UsageData()

    @Synchronized
    private fun save(change: (UsageData) -> UsageData) {
        val updated = change(state.value)
        state.value = updated
        prefs.edit().putString(KEY, json.encodeToString(updated)).apply()
    }

    private companion object {
        const val KEY = "data"
    }
}

/** Anota el consumo de quien no es el chat (Radar, WhatsApp). */
fun AssistantRepository.tracked(log: UsageLog): AssistantRepository = object : AssistantRepository {
    override fun streamReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> = this@tracked.streamReply(settings, history, userText, attachments).onEach { event ->
        if (event is StreamEvent.Usage) log.record(event.usage, null)
        if (event is StreamEvent.Limits) log.updateLimits(event.limits)
    }
}
