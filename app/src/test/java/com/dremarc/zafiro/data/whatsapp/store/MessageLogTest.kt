package com.dremarc.zafiro.data.whatsapp.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MessageLogTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 10 * day

    private fun m(text: String, at: Long, chat: String = "Ana Demo", sender: String = "Ana Demo") =
        StoredMessage(chat, sender, text, at)

    @Test
    fun dedupesRepostedNotification() {
        val log = MessageLog()
        assertTrue(log.add(m("hola", now - 5000), now))
        // La notificación se republica con los mismos mensajes y con otra hora casi igual.
        assertFalse(log.add(m("hola", now - 5000), now))
        assertFalse(log.add(m("  HOLA ", now - 4000), now))
        assertEquals(1, log.snapshot(now).size)
        // Mismo texto mucho después: otro mensaje.
        assertTrue(log.add(m("hola", now - 1000), now))
        assertEquals(2, log.snapshot(now).size)
        // Otro autor o chat: otro mensaje.
        assertTrue(log.add(m("hola", now - 5000, sender = "Leo Demo"), now))
        assertTrue(log.add(m("hola", now - 5000, chat = "Otro"), now))
    }

    @Test
    fun editedMessageReplacesText() {
        val log = MessageLog()
        log.add(m("vengo a las 5", now - 9000), now)
        assertTrue(log.add(m("vengo a las 6", now - 9000), now))
        assertEquals(listOf("vengo a las 6"), log.snapshot(now).map { it.text })
    }

    @Test
    fun pruneByAgeAndCount() {
        val log = MessageLog(maxAgeMs = 7 * day, maxCount = 3)
        assertFalse(log.add(m("viejo", now - 8 * day), now)) // ya caducado
        log.add(m("a", now - 6 * day), now)
        log.add(m("b", now - 4 * day), now)
        log.add(m("c", now - 3 * day), now)
        log.add(m("d", now - 2 * day), now)
        assertEquals(listOf("b", "c", "d"), log.snapshot(now).map { it.text }) // el más viejo sale por tope
        // Con el tiempo, lo que pasa de 7 días se va solo.
        assertEquals(listOf("d"), log.snapshot(now + 5 * day).map { it.text })
        assertEquals(0, log.snapshot(now + 30 * day).size)
    }

    @Test
    fun defaultsAre7DaysAnd500() {
        val log = MessageLog()
        assertEquals(7 * day, log.maxAgeMs)
        assertEquals(500, log.maxCount)
        repeat(600) { log.add(m("msg $it", now - 1000L * (600 - it)), now) }
        val all = log.snapshot(now)
        assertEquals(500, all.size)
        assertEquals("msg 599", all.last().text)
        assertEquals("msg 100", all.first().text)
    }

    @Test
    fun keepsOrderByTimeEvenIfArrivesLate() {
        val log = MessageLog()
        log.add(m("segundo", now - 2000), now)
        log.add(m("primero", now - 90_000), now)
        log.add(m("tercero", now - 1000), now)
        assertEquals(listOf("primero", "segundo", "tercero"), log.snapshot(now).map { it.text })
    }

    @Test
    fun queryByChatSinceAndLimit() {
        val log = MessageLog()
        log.add(m("a1", now - 5 * day), now)
        log.add(m("a2", now - 2 * 3600_000L), now)
        log.add(m("a3", now - 3600_000L), now)
        log.add(m("b1", now - 1800_000L, chat = "Mamá", sender = "Mamá"), now)
        assertEquals(listOf("a1", "a2", "a3"), log.query("ana demo", null, 10, now).map { it.text })
        assertEquals(listOf("a2", "a3"), log.query("Ana Demo", null, 2, now).map { it.text })
        assertEquals(listOf("a2", "a3", "b1"), log.query(null, now - day, 10, now).map { it.text })
        assertTrue(log.query("Pedro", null, 5, now).isEmpty())
        assertTrue(log.query(null, null, 0, now).isEmpty())
    }

    @Test
    fun chatsSummary() {
        val log = MessageLog()
        repeat(5) { log.add(m("a$it", now - 100_000L + it * 10_000L), now) }
        log.add(m("hola", now - 1000, chat = "Mamá", sender = "Mamá"), now)
        val chats = log.chats(now, lastN = 3)
        assertEquals(listOf("Mamá", "Ana Demo"), chats.map { it.chat })
        assertEquals(5, chats[1].count)
        assertEquals(listOf("a2", "a3", "a4"), chats[1].last.map { it.text })
        assertEquals(now - 100_000L + 40_000L, chats[1].lastAt)
    }

    @Test
    fun clearAllAndInfo() {
        val log = MessageLog()
        assertEquals(StoreInfo(0, null), log.info(now))
        log.add(m("x", now - 3000), now)
        log.add(m("y", now - 2000 - 10_000), now)
        assertEquals(StoreInfo(2, now - 12_000), log.info(now))
        log.clearAll()
        assertEquals(StoreInfo(0, null), log.info(now))
    }

    @Test
    fun ignoresBlankAndNormalizes() {
        val log = MessageLog()
        assertFalse(log.add(m("   ", now), now))
        assertFalse(log.add(StoredMessage("", "x", "hola", now), now))
        log.add(StoredMessage("Chat", "", "a\n\n  b", 0), now)
        val stored = log.snapshot(now).single()
        assertEquals("a b", stored.text)
        assertEquals("Chat", stored.sender)
        assertEquals(now, stored.at)
        log.add(m("z".repeat(1000), now - 50_000), now)
        assertEquals(MessageLog.MAX_TEXT, log.snapshot(now).last { it.text.startsWith("z") }.text.length)
    }

    @Test
    fun dedupeAndEditMatchReferenceOnTrickyCases() {
        val log = MessageLog()
        val base = now - 100_000
        assertTrue(log.add(StoredMessage("Ana Demo", "Ana", "Hola  Mundo", base), now))
        // Mismo mensaje tras normalizar (espacios, mayúsculas, saltos), dentro y en el borde de NEAR_MS.
        assertFalse(log.add(StoredMessage(" ana  demo ", "ANA", "hola\nmundo", base + NEAR_MS), now))
        assertFalse(log.add(StoredMessage("Ana Demo", "Ana", "HOLA MUNDO", base - NEAR_MS), now))
        // Un ms fuera de la ventana: mensaje distinto.
        assertTrue(log.add(StoredMessage("Ana Demo", "Ana", "Hola Mundo", base + NEAR_MS + 1), now))
        // Misma hora exacta, otro texto: edición (reemplaza, no añade).
        assertTrue(log.add(StoredMessage("ana demo", "ana", "Adios", base), now))
        assertEquals(listOf("Adios", "Hola Mundo"), log.snapshot(now).map { it.text })
        // Misma hora exacta pero otro autor o chat: no es edición, es nuevo.
        assertTrue(log.add(StoredMessage("Ana Demo", "Leo", "Otro", base), now))
        assertTrue(log.add(StoredMessage("Otro chat", "Ana", "Otro", base), now))
        assertEquals(4, log.snapshot(now).size)
        // Cerca en hora pero texto distinto y hora distinta: nuevo.
        assertTrue(log.add(StoredMessage("Ana Demo", "Ana", "Adios!", base + 1), now))
        assertEquals(5, log.snapshot(now).size)
        // Tras recargar del disco el resultado es el mismo.
        val reload = MessageLog()
        reload.replaceAll(log.snapshot(now), now)
        assertFalse(reload.add(StoredMessage("ANA DEMO", "ana", " adios ", base + 2000), now))
        assertEquals(5, reload.snapshot(now).size)
    }

    @Test
    fun threadSafe() {
        val log = MessageLog()
        val pool = Executors.newFixedThreadPool(8)
        repeat(8) { t ->
            pool.execute { repeat(200) { i -> log.add(m("t$t-$i", now - 1_000_000L + t * 1000L + i * 5000L), now); log.chats(now) } }
        }
        pool.shutdown()
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS))
        val all = log.snapshot(now)
        assertTrue(all.size <= 500)
        assertEquals(all.sortedBy { it.at }, all)
    }
}
