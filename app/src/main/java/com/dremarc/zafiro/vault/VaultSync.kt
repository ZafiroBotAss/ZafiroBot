package com.dremarc.zafiro.vault

import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.repository.ConversationRepository
import com.dremarc.zafiro.memory.MemoryRepository
import com.dremarc.zafiro.memory.MemoryService
import com.dremarc.zafiro.memory.MemorySettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

class VaultSync(
    private val vaultProvider: () -> VaultAccess?,
    private val gate: ActionGate,
    private val settings: MemorySettingsStore,
    private val memory: MemoryService,
    private val repository: MemoryRepository,
    private val pending: PendingPort,
    private val conversations: ConversationRepository,
    private val state: PendingStateStore,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val mutex = Mutex()
    private val lastNote = HashMap<String, String>()
    @Volatile private var appChangedAt = 0L
    @Volatile private var syncing = false
    private var scheduled: Job? = null

    private fun guarded(): Pair<GuardedVault, VaultWriter>? {
        val raw = vaultProvider() ?: return null
        val vault = GuardedVault(raw)
        return vault to VaultWriter(vault, gate)
    }

    fun notePendingChanged() {
        if (syncing) return
        appChangedAt = clock()
        if (!settings.load().vaultConfigured) return
        scheduled?.cancel()
        scheduled = scope.launch {
            delay(DEBOUNCE_MILLIS)
            runCatching { syncPending() }
        }
    }

    fun turnFinished(conversationId: String) {
        if (!settings.load().vaultConfigured) return
        scope.launch {
            runCatching { writeConversation(conversationId) }
            runCatching { syncPending() }
        }
    }

    suspend fun writeConversation(conversationId: String): Boolean = mutex.withLock {
        val (vault, writer) = guarded() ?: return false
        val title = conversations.observeConversations().first().firstOrNull { it.id == conversationId }?.title ?: return false
        val history = conversations.getHistory(conversationId).filter { it.text.isNotBlank() }
        if (history.isEmpty()) return false
        val turns = history.map { NoteTurn(it.role == Role.USER, it.text, it.createdAt) }
        val zoneId = zone()
        val path = ConversationNote.path(conversationId, title, turns.first().at, zoneId)
        val content = ConversationNote.render(conversationId, title, turns, zoneId)
        if (lastNote[conversationId] == path + content.hashCode()) return false
        val wrote = writer.writeIfChanged(path, content)
        for (entry in vault.list(VaultLayout.HISTORY)) {
            if (!entry.isDirectory && entry.path != path && ConversationNote.matchesId(entry.name, conversationId)) writer.remove(entry.path)
        }
        lastNote[conversationId] = path + content.hashCode()
        wrote
    }

    suspend fun syncPending(): PendingSyncOutcome? = mutex.withLock {
        val (vault, writer) = guarded() ?: return null
        syncing = true
        try {
            val text = vault.readText(VaultLayout.PENDING)
            val modified = vault.modifiedAt(VaultLayout.PENDING) ?: 0L
            val outcome = PendingSync.sync(text, modified, appChangedAt, pending, state.load(), zone())
            if (outcome.changed) writer.write(VaultLayout.PENDING, outcome.text, "pendientes")
            state.save(outcome.snapshots)
            outcome
        } finally {
            syncing = false
        }
    }

    suspend fun exportMemories(): Int = mutex.withLock {
        val (vault, writer) = guarded() ?: return 0
        MemoryExport.export(vault, writer, repository.all(), zone())
    }

    suspend fun indexNotes(): Int {
        val current = settings.load()
        if (!current.readNotes || current.notesFolder.isBlank()) return 0
        val (vault, _) = guarded() ?: return 0
        return runCatching { NoteIndexer(vault, memory, repository).index(current.notesFolder) }.getOrDefault(0)
    }

    suspend fun syncAll(): String {
        if (guarded() == null) return "no-vault"
        runCatching { syncPending() }
        val exported = runCatching { exportMemories() }.getOrDefault(0)
        val indexed = indexNotes()
        return "$exported/$indexed"
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 2_000L
    }
}
