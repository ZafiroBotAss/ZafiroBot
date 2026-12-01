package com.dremarc.zafiro.domain.whatsapp

import com.dremarc.zafiro.data.whatsapp.WaChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppActionTest {

    @Test
    fun splitsProseAndProposal() {
        val parts = parseReply("Listo:\n```whatsapp\npara: Ana\nmensaje: Llego tarde.\nPerdona.\n```\n\n_vía Groq_")
        assertEquals(
            listOf(
                ReplyPart.Prose("Listo:"),
                ReplyPart.Send(WaProposal("Ana", "Llego tarde.\nPerdona.")),
                ReplyPart.Prose("_vía Groq_"),
            ),
            parts,
        )
    }

    @Test
    fun malformedBlocksStayAsText() {
        val noMessage = "```whatsapp\npara: Ana\n```"
        assertEquals(listOf(ReplyPart.Prose(noMessage)), parseReply(noMessage))
        val otherCode = "```java\nint x;\n```"
        assertEquals(listOf(ReplyPart.Prose(otherCode)), parseReply(otherCode))
        val unfinished = "```whatsapp\npara: Ana\nmensaje: hola"
        assertEquals(listOf(ReplyPart.Prose(unfinished)), parseReply(unfinished))
    }

    @Test
    fun matchesOnlyWhenUnambiguous() {
        fun chat(title: String, group: Boolean = false, canReply: Boolean = true) =
            WaChat(title, title, group, emptyList(), canReply)
        val ana = chat("Ana María")
        val chats = listOf(ana, chat("Familia Ana", group = true), chat("Luis Pérez"), chat("Luis Rojas"), chat("Eva", canReply = false))
        assertEquals(ana, findReplyChat(chats, "ana maria"))
        assertEquals(ana, findReplyChat(chats, "Ana"))
        assertNull(findReplyChat(chats, "Luis"))
        assertNull(findReplyChat(chats, "Eva"))
        assertNull(findReplyChat(chats, "María"))
        assertNull(findReplyChat(chats, ""))
    }
}
