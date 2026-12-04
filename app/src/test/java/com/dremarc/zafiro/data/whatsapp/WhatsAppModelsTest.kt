package com.dremarc.zafiro.data.whatsapp

import com.dremarc.zafiro.data.claudecode.claudeArgs
import com.dremarc.zafiro.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppModelsTest {

    private fun chat(id: String, vararg messages: WaMessage) = WaChat(id, id, false, messages.toList())

    @Test
    fun cleansUnreadCounter() {
        assertEquals("Grupo POO", cleanTitle("Grupo POO (3 mensajes)"))
        assertEquals("Ana (trabajo)", cleanTitle("Ana (trabajo)"))
        assertEquals("Ana (2 hijos)", cleanTitle("Ana (2 hijos)"))
        assertEquals("Grupo", cleanTitle("Grupo (2 mensajes nuevos)"))
        assertEquals("Grupo", cleanTitle("Grupo (1 new message)"))
    }

    @Test
    fun mergesWithoutDuplicatesAndSortsByRecency() {
        val first = WaMessage("Ana", "hola", 1)
        var chats = mergeChat(emptyList(), chat("a", first))
        chats = mergeChat(chats, chat("b", WaMessage("Leo", "ey", 2)))
        chats = mergeChat(chats, chat("a", WaMessage(null, "voy", 3)))
        // WhatsApp repite el historial y devuelve el mensaje propio con otra hora.
        chats = mergeChat(chats, chat("a", first, WaMessage(null, "voy", 4), WaMessage("Ana", "ok", 5)))
        assertEquals(listOf("a", "b"), chats.map { it.id })
        assertEquals(listOf("hola", "voy", "ok"), chats[0].messages.map { it.text })
        // El mismo texto propio mucho después es otro mensaje.
        chats = mergeChat(chats, chat("a", WaMessage(null, "voy", 100_000)))
        assertEquals(listOf("hola", "voy", "ok", "voy"), chats[0].messages.map { it.text })
    }

    /** Dos mensajes propios iguales con un minuto de diferencia son dos mensajes, no uno. */
    @Test
    fun keepsRepeatedOwnMessagesFromOneNotification() {
        val chats = mergeChat(emptyList(), chat("a", WaMessage(null, "ok", 1_000), WaMessage(null, "ok", 31_000)))
        assertEquals(listOf("ok", "ok"), chats[0].messages.map { it.text })
    }

    /** El eco del envío siempre se añade, aunque el mismo texto propio sea reciente. */
    @Test
    fun appendsOwnEchoEvenIfSameTextWasSentRecently() {
        val chats = appendOwn(mergeChat(emptyList(), chat("a", WaMessage(null, "ok", 1_000))), "a", "ok", 11_000)
        assertEquals(listOf("ok", "ok"), chats[0].messages.map { it.text })
    }

    /** Cuando WhatsApp devuelve el mensaje enviado en una notificación, no se duplica. */
    @Test
    fun notificationCopyOfSentMessageIsNotDuplicated() {
        var chats = appendOwn(mergeChat(emptyList(), chat("a", WaMessage("Ana", "hola", 1))), "a", "voy", 100)
        chats = mergeChat(chats, chat("a", WaMessage("Ana", "hola", 1), WaMessage(null, "voy", 130)))
        assertEquals(listOf("hola", "voy"), chats[0].messages.map { it.text })
    }

    @Test
    fun dropsChatsWhoseNotificationEnded() {
        val chats = listOf(chat("a", WaMessage("x", "1", 1)), chat("b", WaMessage("y", "2", 2)))
        assertEquals(listOf("b"), retainChats(chats, setOf("b")).map { it.id })
    }

    @Test
    fun readsGroupAuthorWithoutMessagingStyle() {
        assertEquals(WaMessage("Ana", "hola: a todos", 1), fallbackMessage("Grupo", "Ana: hola: a todos", true, 1))
        assertEquals(WaMessage("Leo", "Nota: ven", 1), fallbackMessage("Leo", "Nota: ven", false, 1))
        assertEquals(WaMessage("Grupo", "sin autor", 1), fallbackMessage("Grupo", "sin autor", true, 1))
    }

    @Test
    fun requestsStayUnderTheCapAndKeepEveryChat() {
        val long = "x".repeat(2_000)
        val chats = (1..MAX_CHATS).map { id ->
            chat("c$id", *(1..MAX_MESSAGES).map { WaMessage("p", "$it $long", it.toLong()) }.toTypedArray())
        }
        val request = summaryRequest(chats)
        assertTrue(request.length < MAX_REQUEST + MAX_CHATS * 40)
        chats.forEach { assertTrue("Chat: ${it.title}\np: $MAX_MESSAGES " in request) }
        // Con espacio de sobra para varios, se conservan los más recientes en orden.
        val one = transcript(chats[0])
        assertTrue(one.indexOf("p: ${MAX_MESSAGES - 1} ") < one.indexOf("p: $MAX_MESSAGES "))
        assertTrue("p: 1 " !in one)
    }

    @Test
    fun limitsChatsAndMessages() {
        var chats = emptyList<WaChat>()
        repeat(MAX_CHATS + 5) { chats = mergeChat(chats, chat("c$it", WaMessage("x", "m", it.toLong()))) }
        assertEquals(MAX_CHATS, chats.size)
        val long = (1..MAX_MESSAGES + 5).map { WaMessage("x", "m$it", it.toLong()) }
        assertEquals(MAX_MESSAGES, mergeChat(emptyList(), chat("a", *long.toTypedArray()))[0].messages.size)
    }

    /** Los mensajes ajenos nunca llegan a un Claude con herramientas. */
    @Test
    fun claudeRunsWithoutTools() {
        val args = claudeArgs(AppSettings(systemPrompt = draftPrompt()), "hoy")
        assertEquals("", args[args.indexOf("--tools") + 1])
        assertTrue("--allowedTools" !in args)
        assertTrue("--strict-mcp-config" in args)
    }
}
