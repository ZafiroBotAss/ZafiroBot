package com.dremarc.zafiro.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionPolicyTest {
    private fun act(risk: ActionRisk) = AgentAction("x.${risk.name}", risk = risk)

    private fun expected(risk: ActionRisk, level: ConnectionLevel, mode: RunMode): Decision {
        val cap = when (mode) {
            RunMode.SUGGEST -> 0
            RunMode.AUTO, RunMode.GATED -> 1
            RunMode.FULL -> 2
        }
        val eff = minOf(level.ordinal, cap)
        return when (risk) {
            ActionRisk.READ -> Decision.Allow
            ActionRisk.WRITE_INTERNAL -> when {
                eff == 0 -> Decision.Deny("")
                mode == RunMode.GATED -> Decision.NeedsApproval(ApprovalTier.LOW)
                else -> Decision.Allow
            }
            else -> when {
                eff == 0 -> Decision.Deny("")
                eff == 1 && mode != RunMode.GATED -> Decision.Deny("")
                else -> Decision.NeedsApproval(risk.tier)
            }
        }
    }

    @Test
    fun fullMatrixMatchesStricterOf() {
        for (risk in ActionRisk.values()) for (level in ConnectionLevel.values()) for (mode in RunMode.values()) {
            val got = PermissionPolicy.decide(act(risk), level, mode)
            val want = expected(risk, level, mode)
            if (want is Decision.Deny) assertTrue("$risk $level $mode", got is Decision.Deny)
            else assertEquals("$risk $level $mode", want, got)
        }
    }

    @Test
    fun effectiveIsStricter() {
        assertEquals(ConnectionLevel.READONLY, PermissionPolicy.effective(ConnectionLevel.FULL, RunMode.SUGGEST))
        assertEquals(ConnectionLevel.SAFE, PermissionPolicy.effective(ConnectionLevel.FULL, RunMode.GATED))
        assertEquals(ConnectionLevel.READONLY, PermissionPolicy.effective(ConnectionLevel.READONLY, RunMode.FULL))
        assertEquals(ConnectionLevel.FULL, PermissionPolicy.effective(ConnectionLevel.FULL, RunMode.FULL))
    }

    @Test
    fun defaultsDenyEverythingButReads() {
        for (risk in ActionRisk.values()) {
            val d = PermissionPolicy.decide(act(risk))
            if (risk == ActionRisk.READ) assertEquals(Decision.Allow, d) else assertTrue(risk.name, d is Decision.Deny)
        }
        assertEquals(RunMode.GATED, PermissionPolicy.DEFAULT_MODE)
    }

    @Test
    fun dangerNeverAllowedWithoutApproval() {
        for (risk in listOf(ActionRisk.OUTWARD_MESSAGE, ActionRisk.DESTRUCTIVE, ActionRisk.MONEY_OR_CREDENTIALS))
            for (level in ConnectionLevel.values()) for (mode in RunMode.values())
                assertFalse(PermissionPolicy.decide(act(risk), level, mode) is Decision.Allow)
    }

    @Test
    fun classifierDefaultsUnknownToDestructive() {
        assertEquals(ActionRisk.READ, ActionClassifier.infer("get_message"))
        assertEquals(ActionRisk.READ, ActionClassifier.infer("listIssues"))
        assertEquals(ActionRisk.OUTWARD_MESSAGE, ActionClassifier.infer("send_email"))
        assertEquals(ActionRisk.DESTRUCTIVE, ActionClassifier.infer("trash_thread"))
        assertEquals(ActionRisk.MONEY_OR_CREDENTIALS, ActionClassifier.infer("create_payment_link"))
        assertEquals(ActionRisk.WRITE_INTERNAL, ActionClassifier.infer("update_label"))
        assertEquals(ActionRisk.DESTRUCTIVE, ActionClassifier.infer("frobnicate"))
    }
}
