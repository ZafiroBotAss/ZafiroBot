package com.dremarc.zafiro.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ActionGateTest {
    private var now = 10_000L
    private val audit = InMemoryAuditLog()
    private val ledger = OnceLedger(InMemoryLedgerStore(), windowMillis = 60_000, clock = { now }, bootId = "b")
    private val gate = ActionGate(ledger, audit, clock = { now })

    private fun send(text: String) =
        AgentAction("telegram.send", mapOf("text" to text), ActionRisk.OUTWARD_MESSAGE, "envio")

    private suspend fun run(a: AgentAction, mode: RunMode = RunMode.GATED, ok: Boolean = true, counter: IntArray = IntArray(1)) =
        gate.run(a, ConnectionLevel.SAFE, mode, { ok }) { counter[0]++; "r" }

    @Test
    fun executesOnceAndSecondRunIsDuplicate() = runBlocking {
        val n = IntArray(1)
        assertTrue(run(send("a"), counter = n) is GateResult.Executed)
        assertTrue(run(send("a"), counter = n) is GateResult.Duplicate)
        assertEquals(1, n[0])
        assertEquals(
            listOf(AuditEvent.APPROVED, AuditEvent.EXECUTED, AuditEvent.DUPLICATE),
            audit.entries().map { it.event },
        )
    }

    @Test
    fun deniedWhenPolicyForbids() = runBlocking {
        val n = IntArray(1)
        assertTrue(run(send("a"), mode = RunMode.AUTO, counter = n) is GateResult.Denied)
        assertEquals(0, n[0])
        assertEquals(AuditEvent.DENIED, audit.entries().single().event)
    }

    @Test
    fun rejectedApprovalDoesNotRun() = runBlocking {
        val n = IntArray(1)
        assertTrue(run(send("a"), ok = false, counter = n) is GateResult.Rejected)
        assertEquals(0, n[0])
        assertEquals(AuditEvent.REJECTED, audit.entries().single().event)
        assertEquals(null, ledger.entry(send("a").fingerprint))
    }

    @Test
    fun approvalRequestCarriesExactActionHash() = runBlocking {
        val a = send("a")
        var seen: ApprovalRequest? = null
        gate.run(a, ConnectionLevel.SAFE, RunMode.GATED, { seen = it; true }) { 1 }
        assertEquals(a.fingerprint, seen!!.actionHash)
        assertEquals(ApprovalTier.MEDIUM, seen!!.tier)
    }

    @Test
    fun grantIsBoundToExactActionAndSingleUse() = runBlocking {
        val a = send("a")
        gate.grants.grant(a.fingerprint)
        var asked = 0
        val other = gate.run(send("b"), ConnectionLevel.SAFE, RunMode.GATED, { asked++; false }) { 1 }
        assertTrue(other is GateResult.Rejected)
        assertEquals(1, asked)
        val granted = gate.run(a, ConnectionLevel.SAFE, RunMode.GATED, { asked++; false }) { 1 }
        assertTrue(granted is GateResult.Executed)
        assertEquals(1, asked)
        now += 120_000
        val again = gate.run(a, ConnectionLevel.SAFE, RunMode.GATED, { asked++; false }) { 1 }
        assertTrue(again is GateResult.Rejected)
        assertEquals(2, asked)
    }

    @Test
    fun failureIsRecordedAndRetryAllowed() = runBlocking {
        val a = send("a")
        val r = gate.run(a, ConnectionLevel.SAFE, RunMode.GATED, { true }) { error("boom") }
        assertTrue(r is GateResult.Failed)
        assertEquals(LedgerStatus.FAILED, ledger.entry(a.fingerprint)!!.status)
        assertTrue(run(a) is GateResult.Executed)
    }

    @Test
    fun cancellationLeavesUnknownAndAsksOwner() = runBlocking {
        val a = send("a")
        try {
            gate.run(a, ConnectionLevel.SAFE, RunMode.GATED, { true }) { throw CancellationException("x") }
        } catch (_: CancellationException) {
        }
        assertEquals(LedgerStatus.UNKNOWN, ledger.entry(a.fingerprint)!!.status)
        assertEquals(AuditEvent.INTERRUPTED, audit.entries().last().event)

        val reasons = ArrayList<ApprovalReason>()
        val refused = gate.run(a, ConnectionLevel.SAFE, RunMode.GATED, { reasons.add(it.reason); it.reason == ApprovalReason.POLICY }) { 1 }
        assertEquals(GateResult.Rejected(ApprovalReason.UNKNOWN_PREVIOUS), refused)
        assertEquals(listOf(ApprovalReason.POLICY, ApprovalReason.UNKNOWN_PREVIOUS), reasons)

        val accepted = gate.run(a, ConnectionLevel.SAFE, RunMode.GATED, { true }) { 1 }
        assertTrue(accepted is GateResult.Executed)
    }

    @Test
    fun rememberedLowTierSkipsAsking() = runBlocking {
        val w = AgentAction("notes.update", mapOf("id" to "1"), ActionRisk.WRITE_INTERNAL, scope = "notes")
        var asked = 0
        gate.run(w, ConnectionLevel.SAFE, RunMode.GATED, { asked++; true }) { 1 }
        assertEquals(1, asked)
        gate.memory.remember(w.permissionKey, ApprovalTier.LOW)
        gate.run(w, ConnectionLevel.SAFE, RunMode.GATED, { asked++; true }) { 1 }
        assertEquals(1, asked)
        gate.memory.revoke(w.permissionKey)
        gate.run(w, ConnectionLevel.SAFE, RunMode.GATED, { asked++; true }) { 1 }
        assertEquals(2, asked)
    }

    @Test
    fun highTierAlwaysAsksEvenIfRememberedAttempted() = runBlocking {
        val d = AgentAction("files.delete", mapOf("p" to "x"), ActionRisk.DESTRUCTIVE)
        assertFalse(gate.memory.remember(d.permissionKey, ApprovalTier.HIGH))
        var asked = 0
        gate.run(d, ConnectionLevel.FULL, RunMode.FULL, { asked++; true }) { 1 }
        assertEquals(1, asked)
    }

    @Test
    fun readsSkipLedgerAndApproval() = runBlocking {
        val r = AgentAction("mail.list", risk = ActionRisk.READ)
        var n = 0
        gate.run(r, ConnectionLevel.READONLY, RunMode.SUGGEST, { false }) { n++ }
        gate.run(r, ConnectionLevel.READONLY, RunMode.SUGGEST, { false }) { n++ }
        assertEquals(2, n)
    }

    @Test
    fun fileAuditLogAppendsAndReloads() {
        val dir = java.nio.file.Files.createTempDirectory("audit").toFile()
        val log = FileAuditLog(File(dir, "a.jsonl"))
        val g = ActionGate(ledger, log, clock = { now })
        runBlocking { g.run(send("z"), ConnectionLevel.SAFE, RunMode.GATED, { true }) { 1 } }
        val again = FileAuditLog(File(dir, "a.jsonl")).entries()
        assertEquals(listOf(AuditEvent.APPROVED, AuditEvent.EXECUTED), again.map { it.event })
        dir.deleteRecursively()
    }
}
