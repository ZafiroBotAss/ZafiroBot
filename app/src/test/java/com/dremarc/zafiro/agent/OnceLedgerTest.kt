package com.dremarc.zafiro.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OnceLedgerTest {
    private var now = 1_000L
    private val store = InMemoryLedgerStore()
    private fun ledger(boot: String = "boot-1", s: LedgerStore = store) =
        OnceLedger(s, windowMillis = 1_000L, clock = { now }, bootId = boot)

    private fun action(text: String = "hola") =
        AgentAction("telegram.send", mapOf("text" to text), ActionRisk.OUTWARD_MESSAGE, "envio")

    @Test
    fun fingerprintNormalizesAndDiffers() {
        val a = Fingerprint.of(" Send ", mapOf("B" to "x  y", "a" to "1"))
        val b = Fingerprint.of("send", mapOf("a" to "1", "b" to " x y "))
        assertEquals(a, b)
        assertEquals(64, a.length)
        assertNotEquals(a, Fingerprint.of("send", mapOf("a" to "1", "b" to "x z")))
        assertNotEquals(Fingerprint.of("s", mapOf("ab" to "c")), Fingerprint.of("s", mapOf("a" to "bc")))
    }

    @Test
    fun pendingThenDoneThenDuplicateWithinWindow() {
        val l = ledger()
        val a = action()
        assertEquals(LedgerVerdict.Proceed, l.begin(a))
        assertEquals(LedgerStatus.PENDING, l.entry(a.fingerprint)!!.status)
        assertTrue(l.begin(a) is LedgerVerdict.InFlight)
        l.finish(a, true)
        now += 999
        assertTrue(l.begin(a) is LedgerVerdict.Duplicate)
        assertEquals(LedgerStatus.DONE, l.entry(a.fingerprint)!!.status)
    }

    @Test
    fun windowExpiresAndAllowsRerun() {
        val l = ledger()
        val a = action()
        l.begin(a)
        l.finish(a, true)
        now += 1_000
        assertEquals(LedgerVerdict.Proceed, l.begin(a))
    }

    @Test
    fun failedCanBeRetried() {
        val l = ledger()
        val a = action()
        l.begin(a)
        l.finish(a, false)
        assertEquals(LedgerStatus.FAILED, l.entry(a.fingerprint)!!.status)
        assertEquals(LedgerVerdict.Proceed, l.begin(a))
    }

    @Test
    fun interruptedAndOtherBootBecomeUnknown() {
        val l = ledger()
        val a = action()
        l.begin(a)
        l.interrupted(a)
        assertTrue(l.begin(a) is LedgerVerdict.Unknown)
        assertEquals(LedgerVerdict.Proceed, l.begin(a, acknowledgeUnknown = true))

        val b = action("otro")
        l.begin(b)
        val next = ledger("boot-2")
        assertTrue(next.check(b) is LedgerVerdict.Unknown)
        assertEquals(2, next.recover())
        assertEquals(LedgerStatus.UNKNOWN, next.entry(b.fingerprint)!!.status)
        assertEquals(LedgerStatus.UNKNOWN, next.entry(a.fingerprint)!!.status)
    }

    @Test
    fun differentArgsAreNotDuplicates() {
        val l = ledger()
        l.begin(action("a"))
        l.finish(action("a"), true)
        assertEquals(LedgerVerdict.Proceed, l.begin(action("b")))
    }

    @Test
    fun fileStorePersistsWithoutSecrets() {
        val dir = java.nio.file.Files.createTempDirectory("ledger").toFile()
        val file = File(dir, "ledger.json")
        val secret = AgentAction("telegram.send", mapOf("text" to "clave 123456789"), ActionRisk.OUTWARD_MESSAGE, "token abc123 a juan@x.com")
        val l = ledger(s = FileLedgerStore(file))
        l.begin(secret)
        l.finish(secret, true)
        val reloaded = FileLedgerStore(file).get(secret.fingerprint)!!
        assertEquals(LedgerStatus.DONE, reloaded.status)
        val raw = file.readText()
        assertTrue(!raw.contains("123456789") && !raw.contains("juan@x.com") && !raw.contains("abc123"))
        dir.deleteRecursively()
    }

    @Test
    fun redactionMasksSecrets() {
        val r = Redaction.redact("mail a ana@x.com con https://a.b/c?t=1 y 1234567890")
        assertTrue(!r.contains("ana@x.com") && !r.contains("https") && !r.contains("1234567890"))
    }
}
