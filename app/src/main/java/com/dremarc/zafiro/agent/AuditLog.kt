package com.dremarc.zafiro.agent

import kotlinx.serialization.Serializable

enum class AuditEvent { DENIED, APPROVED, REJECTED, DUPLICATE, EXECUTED, FAILED, INTERRUPTED }

@Serializable
data class AuditEntry(
    val timestamp: Long,
    val event: AuditEvent,
    val action: String,
    val fingerprint: String,
    val risk: ActionRisk,
    val level: ConnectionLevel,
    val mode: RunMode,
    val detail: String = "",
)

interface AuditLog {
    fun append(entry: AuditEntry)
    fun entries(): List<AuditEntry>
}

class InMemoryAuditLog : AuditLog {
    private val items = ArrayList<AuditEntry>()

    @Synchronized
    override fun append(entry: AuditEntry) {
        items.add(entry)
    }

    @Synchronized
    override fun entries(): List<AuditEntry> = items.toList()
}
