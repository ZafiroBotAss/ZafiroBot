package com.dremarc.zafiro.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

sealed interface GateResult<out T> {
    data class Executed<T>(val value: T) : GateResult<T>
    data class Duplicate(val entry: LedgerEntry) : GateResult<Nothing>
    data class Denied(val reason: String) : GateResult<Nothing>
    data class Rejected(val reason: ApprovalReason) : GateResult<Nothing>
    data class Failed(val error: Throwable) : GateResult<Nothing>
}

class ActionGate(
    private val ledger: OnceLedger,
    private val audit: AuditLog,
    val memory: ApprovalMemory = ApprovalMemory(),
    val grants: ApprovalGrants = ApprovalGrants(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun <T> run(
        action: AgentAction,
        level: ConnectionLevel,
        mode: RunMode,
        approve: suspend (ApprovalRequest) -> Boolean,
        block: suspend () -> T,
    ): GateResult<T> {
        val decision = PermissionPolicy.decide(action, level, mode)
        if (decision is Decision.Deny) {
            record(AuditEvent.DENIED, action, level, mode, decision.reason)
            return GateResult.Denied(decision.reason)
        }
        val tracked = action.risk.outward
        var verdict: LedgerVerdict = if (tracked) ledger.check(action) else LedgerVerdict.Proceed
        duplicateOf(verdict)?.let { return duplicate(it, action, level, mode) }

        if (decision is Decision.NeedsApproval) {
            val request = ApprovalRequest(action, decision.tier, ApprovalReason.POLICY, level, mode)
            if (!isApproved(request, approve)) {
                record(AuditEvent.REJECTED, action, level, mode, "tier ${decision.tier}")
                return GateResult.Rejected(ApprovalReason.POLICY)
            }
            record(AuditEvent.APPROVED, action, level, mode, "tier ${decision.tier}")
        }

        var acknowledged = false
        if (verdict is LedgerVerdict.Unknown) {
            val tier = maxOf(ApprovalTier.MEDIUM, (decision as? Decision.NeedsApproval)?.tier ?: ApprovalTier.MEDIUM)
            val request = ApprovalRequest(action, tier, ApprovalReason.UNKNOWN_PREVIOUS, level, mode)
            if (!ask(request, approve)) {
                record(AuditEvent.REJECTED, action, level, mode, "previous run unknown")
                return GateResult.Rejected(ApprovalReason.UNKNOWN_PREVIOUS)
            }
            acknowledged = true
        }

        if (tracked) {
            verdict = ledger.begin(action, acknowledged)
            duplicateOf(verdict)?.let { return duplicate(it, action, level, mode) }
        }

        val outcome = try {
            Result.success(block())
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                if (tracked) ledger.interrupted(action)
                recordSafely(AuditEvent.INTERRUPTED, action, level, mode, "cancelled")
            }
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }

        return outcome.fold(
            onSuccess = { value ->
                if (tracked) ledger.finish(action, success = true)
                recordSafely(AuditEvent.EXECUTED, action, level, mode, action.summary)
                GateResult.Executed(value)
            },
            onFailure = { error ->
                if (tracked) ledger.finish(action, success = false, summary = action.summary)
                recordSafely(AuditEvent.FAILED, action, level, mode, error.javaClass.simpleName)
                GateResult.Failed(error)
            },
        )
    }

    private suspend fun isApproved(request: ApprovalRequest, approve: suspend (ApprovalRequest) -> Boolean): Boolean {
        if (memory.canRemember(request.tier) && memory.isRemembered(request.action.permissionKey)) return true
        if (grants.consume(request.actionHash)) return true
        return ask(request, approve)
    }

    private suspend fun ask(request: ApprovalRequest, approve: suspend (ApprovalRequest) -> Boolean): Boolean =
        try {
            approve(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            false
        }

    private fun duplicateOf(verdict: LedgerVerdict): LedgerEntry? = when (verdict) {
        is LedgerVerdict.Duplicate -> verdict.entry
        is LedgerVerdict.InFlight -> verdict.entry
        else -> null
    }

    private fun duplicate(entry: LedgerEntry, action: AgentAction, level: ConnectionLevel, mode: RunMode): GateResult<Nothing> {
        record(AuditEvent.DUPLICATE, action, level, mode, "previous ${entry.status}")
        return GateResult.Duplicate(entry)
    }

    private fun record(event: AuditEvent, action: AgentAction, level: ConnectionLevel, mode: RunMode, detail: String) {
        audit.append(
            AuditEntry(clock(), event, action.name, action.fingerprint, action.risk, level, mode, Redaction.redact(detail)),
        )
    }

    private fun recordSafely(event: AuditEvent, action: AgentAction, level: ConnectionLevel, mode: RunMode, detail: String) {
        runCatching { record(event, action, level, mode, detail) }
    }
}
