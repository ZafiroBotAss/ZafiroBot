package com.dremarc.grokbot.domain.routing

import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.model.Attachment
import com.dremarc.grokbot.domain.model.ChatMessage
import com.dremarc.grokbot.domain.model.FreeProvider
import com.dremarc.grokbot.domain.model.FreeProviderSettings
import com.dremarc.grokbot.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatRouterTest {

    private fun settings(
        freeOn: Boolean = true,
        keys: Map<FreeProvider, String> = mapOf(FreeProvider.GROQ to "clave"),
        google: Boolean = false,
        web: Boolean = false,
    ) = AppSettings(
        freeAiEnabled = freeOn,
        googleEnabled = google,
        webSearchEnabled = web,
        freeAi = keys.mapValues { FreeProviderSettings(apiKey = it.value) },
    )

    private fun message(role: Role, text: String) = ChatMessage(
        id = 1L,
        conversationId = "c",
        role = role,
        text = text,
        createdAt = 0L,
    )

    private val groq = ChatRoute.Free(listOf(FreeProvider.GROQ))
    private val image = Attachment.Image("foto.jpg", "image/jpeg", "AAAA")
    private val pdf = Attachment.Pdf("doc.pdf", "AAAA")
    private val textFile = Attachment.Text("notas.txt", "hola")

    @Test
    fun simpleChatGoesFreeInProviderOrderWithKeysOnly() {
        val route = ChatRouter.route(
            settings(keys = mapOf(FreeProvider.OPENROUTER to "k", FreeProvider.GROQ to "k")),
            emptyList(),
            emptyList(),
        )
        assertEquals(ChatRoute.Free(listOf(FreeProvider.GROQ, FreeProvider.OPENROUTER)), route)
    }

    @Test
    fun blankKeyDoesNotCount() {
        val route = ChatRouter.route(settings(keys = mapOf(FreeProvider.GROQ to "   ")), emptyList(), emptyList())
        assertEquals(ChatRoute.Claude, route)
    }

    @Test
    fun disabledFreeAiUsesClaude() {
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings(freeOn = false), emptyList(), emptyList()))
    }

    @Test
    fun withoutKeysUsesClaude() {
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings(keys = emptyMap()), emptyList(), emptyList()))
    }

    @Test
    fun googleUsesClaude() {
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings(google = true), emptyList(), emptyList()))
    }

    @Test
    fun webSearchUsesClaude() {
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings(web = true), emptyList(), emptyList()))
    }

    @Test
    fun imageOrPdfUsesClaude() {
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings(), emptyList(), listOf(image)))
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings(), emptyList(), listOf(pdf)))
    }

    @Test
    fun textAttachmentStaysFree() {
        assertEquals(groq, ChatRouter.route(settings(), emptyList(), listOf(textFile)))
    }

    @Test
    fun googleMarkedAnswerInHistoryUsesClaude() {
        val history = listOf(
            message(Role.USER, "¿qué tengo hoy?"),
            message(Role.ASSISTANT, "Tienes una reunión a las 10." + ResponseMarks.via(ResponseMarks.GOOGLE)),
        )
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings(), history, emptyList()))
    }

    @Test
    fun markInUserMessageDoesNotBlockFree() {
        val history = listOf(message(Role.USER, ResponseMarks.via(ResponseMarks.GOOGLE)))
        assertEquals(groq, ChatRouter.route(settings(), history, emptyList()))
    }

    @Test
    fun freeAnswerMarkDoesNotBlockFree() {
        val history = listOf(message(Role.ASSISTANT, "Hola" + ResponseMarks.via("Groq")))
        assertEquals(groq, ChatRouter.route(settings(), history, emptyList()))
    }
}
