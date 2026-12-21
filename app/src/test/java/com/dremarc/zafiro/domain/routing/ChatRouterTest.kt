package com.dremarc.zafiro.domain.routing

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        freeAi = keys.mapValues { FreeProviderSettings(apiKeys = listOf(it.value)) },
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
    fun localComesLastInAutoAfterCloudProviders() {
        val mixed = settings(keys = mapOf(FreeProvider.LOCAL to "k", FreeProvider.GROQ to "k"))
        assertEquals(
            ChatRoute.Free(listOf(FreeProvider.GROQ, FreeProvider.LOCAL)),
            ChatRouter.route(mixed, emptyList(), emptyList()),
        )
        assertEquals(
            ChatRoute.Free(listOf(FreeProvider.LOCAL)),
            ChatRouter.route(settings(keys = mapOf(FreeProvider.LOCAL to "k")), emptyList(), emptyList()),
        )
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

    @Test
    fun chatWithMcpDataStaysOnClaude() {
        val settings = AppSettings(freeAiEnabled = true, freeAi = mapOf(FreeProvider.GROQ to FreeProviderSettings(apiKeys = listOf("k"))))
        val history = listOf(
            ChatMessage(1, "c", Role.ASSISTANT, ResponseMarks.EXTENSIONS_HEADER + "dato", 0),
        )
        assertEquals(ChatRoute.Claude, ChatRouter.route(settings, history, emptyList()))
    }

    @Test
    fun deletedKeyOfChosenProviderDoesNotFallToAnother() {
        val settings = AppSettings(
            freeAiEnabled = true,
            engine = FreeProvider.GEMINI.name,
            freeAi = mapOf(FreeProvider.GROK to FreeProviderSettings(apiKeys = listOf("k"))),
        )
        val route = ChatRouter.route(settings, emptyList(), emptyList())
        assertTrue(route is ChatRoute.Unavailable)
        assertEquals("Gemini", (route as ChatRoute.Unavailable).label)
    }

    @Test
    fun openCodeChoiceRoutesToOpenCodeEvenWithoutFreeAi() {
        val chosen = settings(freeOn = false).copy(engine = AppSettings.ENGINE_OPENCODE)
        assertEquals(ChatRoute.OpenCode, ChatRouter.route(chosen, emptyList(), emptyList()))
    }

    @Test
    fun openCodeChoiceStillGoesToClaudeForPrivateOrImageChats() {
        val chosen = settings(google = true).copy(engine = AppSettings.ENGINE_OPENCODE)
        assertEquals(ChatRoute.Claude, ChatRouter.route(chosen, emptyList(), emptyList()))
        assertEquals(ChatRoute.Claude, ChatRouter.route(chosen.copy(googleEnabled = false), emptyList(), listOf(image)))
    }

    @Test
    fun claudeChoiceStaysOnClaude() {
        val chosen = settings().copy(engine = AppSettings.ENGINE_CLAUDE)
        assertEquals(ChatRoute.Claude, ChatRouter.route(chosen, emptyList(), emptyList()))
    }

    @Test
    fun paidProviderOnlyAnswersWhenChosen() {
        val onlyPaid = settings(keys = mapOf(FreeProvider.GROK to "k"))
        assertEquals(ChatRoute.Claude, ChatRouter.route(onlyPaid, emptyList(), emptyList()))
        val mixed = settings(keys = mapOf(FreeProvider.GROK to "k", FreeProvider.GROQ to "k"))
        assertEquals(groq, ChatRouter.route(mixed, emptyList(), emptyList()))
        assertEquals(
            ChatRoute.Free(listOf(FreeProvider.GROK), strict = true),
            ChatRouter.route(onlyPaid.copy(engine = FreeProvider.GROK.name), emptyList(), emptyList()),
        )
    }

    private fun custom(auto: Boolean = false, key: String = "k") =
        CustomProvider("u1", "Mi IA", "https://api.example.com/v1", "m", key, auto)

    @Test
    fun customProviderJoinsAutoOnlyWhenEnabledAndAfterBuiltIns() {
        val keys = mapOf(FreeProvider.LOCAL to "k", FreeProvider.GROQ to "k")
        val off = settings(keys = keys).copy(customProviders = listOf(custom()))
        assertEquals(
            ChatRoute.Free(listOf(FreeProvider.GROQ, FreeProvider.LOCAL)),
            ChatRouter.route(off, emptyList(), emptyList()),
        )
        val on = off.copy(customProviders = listOf(custom(auto = true)))
        assertEquals(
            ChatRoute.Free(listOf(FreeProvider.GROQ, FreeProvider.LOCAL, custom(auto = true))),
            ChatRouter.route(on, emptyList(), emptyList()),
        )
    }

    @Test
    fun chosenCustomProviderIsStrictAndADeletedOneNeverFallsBack() {
        val chosen = settings().copy(customProviders = listOf(custom()), engine = custom().id)
        assertEquals(ChatRoute.Free(listOf(custom()), strict = true), ChatRouter.route(chosen, emptyList(), emptyList()))
        val deleted = chosen.copy(customProviders = emptyList())
        assertTrue(ChatRouter.route(deleted, emptyList(), emptyList()) is ChatRoute.Unavailable)
        val noKey = chosen.copy(customProviders = listOf(custom(key = "")))
        assertTrue(ChatRouter.route(noKey, emptyList(), emptyList()) is ChatRoute.Unavailable)
    }

    @Test
    fun newPaidProvidersNeverAnswerInAutomatic() {
        val paid = listOf(FreeProvider.OPENAI, FreeProvider.MISTRAL, FreeProvider.DEEPSEEK, FreeProvider.CEREBRAS)
        assertTrue(paid.all { it.paid })
        assertEquals(
            ChatRoute.Claude,
            ChatRouter.route(settings(keys = paid.associateWith { "k" }), emptyList(), emptyList()),
        )
    }
}
