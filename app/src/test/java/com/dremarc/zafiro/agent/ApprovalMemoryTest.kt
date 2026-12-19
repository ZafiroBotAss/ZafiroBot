package com.dremarc.zafiro.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalMemoryTest {
    @Test
    fun remembersOnlyTrivialAndLow() {
        val m = ApprovalMemory()
        assertTrue(m.remember("a", ApprovalTier.TRIVIAL))
        assertTrue(m.remember("b", ApprovalTier.LOW))
        assertFalse(m.remember("c", ApprovalTier.MEDIUM))
        assertFalse(m.remember("d", ApprovalTier.HIGH))
        assertFalse(m.isRemembered("c"))
        assertFalse(m.isRemembered("d"))
        assertTrue(m.isRemembered("a"))
    }

    @Test
    fun revocation() {
        val m = ApprovalMemory()
        m.remember("a", ApprovalTier.LOW)
        m.remember("b", ApprovalTier.LOW)
        assertTrue(m.revoke("a"))
        assertFalse(m.isRemembered("a"))
        assertFalse(m.revoke("a"))
        m.revokeAll()
        assertTrue(m.keys().isEmpty())
    }

    @Test
    fun grantsAreSingleUseAndExpire() {
        var now = 0L
        val g = ApprovalGrants(ttlMillis = 100, clock = { now })
        g.grant("h")
        assertTrue(g.consume("h"))
        assertFalse(g.consume("h"))
        g.grant("h")
        now = 100
        assertFalse(g.consume("h"))
    }
}
