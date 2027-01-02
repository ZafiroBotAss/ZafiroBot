package com.dremarc.zafiro.data.whatsapp.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryVault : MessageVault {
    var text: String? = null
    var writes = 0
    override fun read() = text
    override fun write(text: String) { this.text = text; writes++ }
    override fun delete() { text = null }
}

class WhatsAppMessageStoreTest {
    private val day = 24L * 60 * 60 * 1000
    private var now = 10 * day

    private fun store(vault: MessageVault = InMemoryVault(), schedule: (() -> Unit) -> Unit = { it() }) =
        WhatsAppMessageStore(vault, clock = { now }, schedule = schedule)

    private fun m(text: String, at: Long = now - 1000, chat: String = "Ana Demo") = StoredMessage(chat, chat, text, at)

    @Test
    fun savesEncryptedBlobAndReloads() {
        val vault = InMemoryVault()
        val s = store(vault)
        assertTrue(s.add(m("hola")))
        assertFalse(s.add(m("hola")))
        assertEquals(1, vault.writes)
        // Otro arranque de la app: carga lo guardado.
        val again = store(vault)
        assertEquals(listOf("hola"), again.snapshot().map { it.text })
        assertEquals(1, again.info().count)
    }

    @Test
    fun clearAllDeletesFileAndCancelsPendingSave() {
        val vault = InMemoryVault()
        val pending = mutableListOf<() -> Unit>()
        val s = store(vault) { pending += it }
        s.add(m("secreto"))
        assertNull(vault.text) // aún no se escribió
        s.clearAll()
        pending.forEach { it() } // el guardado diferido no debe resucitar nada
        assertNull(vault.text)
        assertEquals(0, s.info().count)
        assertTrue(store(vault).snapshot().isEmpty())
    }

    @Test
    fun clearAllAlsoWipesDiskContent() {
        val vault = InMemoryVault()
        val s = store(vault)
        s.add(m("uno"))
        assertTrue(vault.text!!.contains("uno"))
        s.clearAll()
        assertNull(vault.text)
    }

    @Test
    fun expiredMessagesAreForgottenOnDiskToo() {
        val vault = InMemoryVault()
        val s = store(vault)
        s.add(m("viejo"))
        now += 8 * day
        assertTrue(s.snapshot().isEmpty())
        assertFalse(vault.text!!.contains("viejo"))
    }

    @Test
    fun corruptOrUnreadableVaultStartsEmpty() {
        val vault = InMemoryVault().apply { text = "no es json" }
        assertTrue(store(vault).snapshot().isEmpty())
        val failing = object : MessageVault {
            override fun read(): String? = throw IllegalStateException("keystore")
            override fun write(text: String) = throw IllegalStateException("keystore")
            override fun delete() = throw IllegalStateException("keystore")
        }
        val s = store(failing)
        assertTrue(s.add(m("x"))) // sigue funcionando en memoria
        s.clearAll()
        assertTrue(s.snapshot().isEmpty())
    }

    @Test
    fun codecRoundTripKeepsOnlyMinimalFields() {
        val list = listOf(StoredMessage("Grupo Demo", "Leo Demo", "ñandú \"ok\"", 5, true))
        val text = MessageCodec.encode(list)
        assertEquals(list, MessageCodec.decode(text))
        assertFalse(text.contains("phone") || text.contains("number"))
    }
}
