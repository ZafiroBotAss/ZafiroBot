package com.dremarc.zafiro.agent

import kotlinx.serialization.Serializable
import java.util.UUID

enum class LedgerStatus { PENDING, DONE, FAILED, UNKNOWN }

@Serializable
data class LedgerEntry(
    val fingerprint: String,
    val action: String,
    val status: LedgerStatus,
    val bootId: String,
    val startedAt: Long,
    val updatedAt: Long,
    val summary: String = "",
)

interface LedgerStore {
    fun get(fingerprint: String): LedgerEntry?
    fun put(entry: LedgerEntry)
    fun remove(fingerprint: String)
    fun all(): List<LedgerEntry>
}

class InMemoryLedgerStore : LedgerStore {
    private val items = LinkedHashMap<String, LedgerEntry>()

    @Synchronized
    override fun get(fingerprint: String): LedgerEntry? = items[fingerprint]

    @Synchronized
    override fun put(entry: LedgerEntry) {
        items[entry.fingerprint] = entry
    }

    @Synchronized
    override fun remove(fingerprint: String) {
        items.remove(fingerprint)
    }

    @Synchronized
    override fun all(): List<LedgerEntry> = items.values.toList()
}

sealed interface LedgerVerdict {
    data object Proceed : LedgerVerdict
    data class Duplicate(val entry: LedgerEntry) : LedgerVerdict
    data class InFlight(val entry: LedgerEntry) : LedgerVerdict
    data class Unknown(val entry: LedgerEntry) : LedgerVerdict
}

class OnceLedger(
    private val store: LedgerStore,
    private val windowMillis: Long = 60_000L,
    private val retentionMillis: Long = 7 * 24 * 3_600_000L,
    private val clock: () -> Long = System::currentTimeMillis,
    val bootId: String = UUID.randomUUID().toString(),
) {
    @Synchronized
    fun check(action: AgentAction): LedgerVerdict {
        val entry = store.get(action.fingerprint) ?: return LedgerVerdict.Proceed
        val window = action.dedupeWindowMillis ?: windowMillis
        return when (entry.status) {
            LedgerStatus.PENDING ->
                if (entry.bootId == bootId) LedgerVerdict.InFlight(entry) else LedgerVerdict.Unknown(entry)
            LedgerStatus.UNKNOWN -> LedgerVerdict.Unknown(entry)
            LedgerStatus.DONE ->
                if (clock() - entry.updatedAt < window) LedgerVerdict.Duplicate(entry) else LedgerVerdict.Proceed
            LedgerStatus.FAILED -> LedgerVerdict.Proceed
        }
    }

    @Synchronized
    fun begin(action: AgentAction, acknowledgeUnknown: Boolean = false): LedgerVerdict {
        prune()
        val verdict = check(action)
        val proceed = verdict is LedgerVerdict.Proceed || (verdict is LedgerVerdict.Unknown && acknowledgeUnknown)
        if (!proceed) return verdict
        val now = clock()
        store.put(
            LedgerEntry(action.fingerprint, action.name, LedgerStatus.PENDING, bootId, now, now, action.summary),
        )
        return LedgerVerdict.Proceed
    }

    @Synchronized
    fun finish(action: AgentAction, success: Boolean, summary: String = action.summary) {
        update(action.fingerprint) {
            it.copy(
                status = if (success) LedgerStatus.DONE else LedgerStatus.FAILED,
                updatedAt = clock(),
                summary = Redaction.redact(summary),
            )
        }
    }

    @Synchronized
    fun interrupted(action: AgentAction) {
        update(action.fingerprint) { it.copy(status = LedgerStatus.UNKNOWN, updatedAt = clock()) }
    }

    @Synchronized
    fun recover(): Int {
        var changed = 0
        for (entry in store.all()) {
            if (entry.status == LedgerStatus.PENDING && entry.bootId != bootId) {
                store.put(entry.copy(status = LedgerStatus.UNKNOWN, updatedAt = clock()))
                changed++
            }
        }
        return changed
    }

    @Synchronized
    fun entry(fingerprint: String): LedgerEntry? = store.get(fingerprint)

    private fun update(fingerprint: String, change: (LedgerEntry) -> LedgerEntry) {
        val current = store.get(fingerprint) ?: return
        store.put(change(current))
    }

    private fun prune() {
        val limit = clock() - retentionMillis
        for (entry in store.all()) {
            val stale = entry.updatedAt < limit
            if (stale && entry.status != LedgerStatus.UNKNOWN && entry.status != LedgerStatus.PENDING) {
                store.remove(entry.fingerprint)
            }
        }
    }
}
