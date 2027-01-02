package com.dremarc.zafiro.data.routing

import com.dremarc.zafiro.data.freeai.FreeProviderStream
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.model.TokenUsage
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.domain.welcome.QwenGuide
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RoutingAssistantRepositoryTest {

    /** Claude simulado: responde un texto y cuenta las llamadas. */
    private class FakeClaude(private val text: String) : AssistantRepository {
        var calls = 0

        override fun streamReply(
            settings: AppSettings,
            history: List<ChatMessage>,
            userText: String,
            attachments: List<Attachment>,
        ): Flow<StreamEvent> = flow {
            calls++
            emit(StreamEvent.TextDelta(text))
        }
    }

    /** Proveedores gratis simulados: anota a cuáles se les pregunta. */
    private class FakeFree(private val replies: Map<ChatProvider, Flow<StreamEvent>>) : FreeProviderStream {
        val asked = mutableListOf<ChatProvider>()

        override fun stream(
            provider: ChatProvider,
            settings: AppSettings,
            history: List<ChatMessage>,
            userText: String,
            attachments: List<Attachment>,
        ): Flow<StreamEvent> {
            asked += provider
            return replies[provider] ?: flow { throw ChatException(AppError.Network) }
        }
    }

    private fun ok(text: String): Flow<StreamEvent> = flow { emit(StreamEvent.TextDelta(text)) }

    private fun empty(): Flow<StreamEvent> = flow { }

    private fun failBefore(error: AppError): Flow<StreamEvent> = flow { throw ChatException(error) }

    private fun failAfter(text: String, error: AppError): Flow<StreamEvent> = flow {
        emit(StreamEvent.TextDelta(text))
        throw ChatException(error)
    }

    private fun settings(
        apiKey: String = "",
        google: Boolean = false,
        keys: Map<FreeProvider, String> = mapOf(FreeProvider.GROQ to "k1", FreeProvider.GEMINI to "k2"),
    ) = AppSettings(
        apiKey = apiKey,
        freeAiEnabled = true,
        googleEnabled = google,
        freeAi = keys.mapValues { FreeProviderSettings(apiKeys = listOf(it.value)) },
    )

    private fun replyOf(
        repo: RoutingAssistantRepository,
        settings: AppSettings,
    ): List<StreamEvent> = runBlocking {
        repo.streamReply(settings, emptyList(), "hola", emptyList()).toList()
    }

    private fun textOf(events: List<StreamEvent>): String =
        events.filterIsInstance<StreamEvent.TextDelta>().joinToString("") { it.text }

    @Test
    fun rateLimitedGroqFallsBackToGemini() {
        val free = FakeFree(
            mapOf(
                FreeProvider.GROQ to failBefore(AppError.RateLimited),
                FreeProvider.GEMINI to ok("hola"),
            ),
        )
        val claude = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = free)

        val events = replyOf(repo, settings())

        assertEquals("hola" + ResponseMarks.via("Gemini"), textOf(events))
        assertEquals(listOf(FreeProvider.GROQ, FreeProvider.GEMINI), free.asked)
        assertEquals(0, claude.calls)
    }

    @Test
    fun allFreeFailingGoesToClaudeWithoutMark() {
        val free = FakeFree(
            mapOf(
                FreeProvider.GROQ to failBefore(AppError.Network),
                FreeProvider.GEMINI to empty(),
            ),
        )
        val claudeCode = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = FakeClaude("api"), claudeCode = claudeCode, free = free)

        val events = replyOf(repo, settings())

        assertEquals("cc", textOf(events))
        assertEquals(listOf(FreeProvider.GROQ, FreeProvider.GEMINI), free.asked)
        assertEquals(1, claudeCode.calls)
    }

    @Test
    fun errorAfterFirstTextIsNotRetried() {
        val free = FakeFree(
            mapOf(
                FreeProvider.GROQ to failAfter("par", AppError.Server("corte")),
                FreeProvider.GEMINI to ok("nunca"),
            ),
        )
        val claude = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = free)
        val seen = mutableListOf<StreamEvent>()
        var error: ChatException? = null

        runBlocking {
            try {
                repo.streamReply(settings(), emptyList(), "hola", emptyList()).collect { seen += it }
            } catch (e: ChatException) {
                error = e
            }
        }

        assertNotNull(error)
        assertEquals("par", textOf(seen))
        assertEquals(listOf(FreeProvider.GROQ), free.asked)
        assertEquals(0, claude.calls)
    }

    @Test
    fun googleAnswerGetsVisibleMarkAndNeverReachesFree() {
        val free = FakeFree(emptyMap())
        val claudeCode = FakeClaude("Tienes una reunión.")
        val repo = RoutingAssistantRepository(anthropicApi = FakeClaude("api"), claudeCode = claudeCode, free = free)

        val events = replyOf(repo, settings(google = true))

        assertEquals(ResponseMarks.GOOGLE_HEADER + "Tienes una reunión.", textOf(events))
        assertEquals(true, ResponseMarks.isGoogle(textOf(events.filterIsInstance<StreamEvent.TextDelta>().take(1))))
        assertEquals(emptyList<FreeProvider>(), free.asked)
        assertEquals(1, claudeCode.calls)
    }

    @Test
    fun claudeWithApiKeyUsesApiAndNoFreeProvider() {
        val free = FakeFree(emptyMap())
        val api = FakeClaude("api")
        val claudeCode = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = api, claudeCode = claudeCode, free = free)

        val events = replyOf(repo, settings(apiKey = "sk-test", keys = emptyMap()))

        assertEquals("api", textOf(events))
        assertEquals(0, claudeCode.calls)
        assertEquals(emptyList<FreeProvider>(), free.asked)
    }

    @Test
    fun openCodeChoiceAnswersFromOpenCodeWithMarkAndNotClaude() {
        val claude = FakeClaude("cc")
        val openCode = FakeClaude("oc")
        val repo = RoutingAssistantRepository(
            anthropicApi = claude,
            claudeCode = claude,
            free = FakeFree(emptyMap()),
            openCode = openCode,
        )

        val events = replyOf(repo, settings().copy(engine = AppSettings.ENGINE_OPENCODE))

        assertEquals("oc" + ResponseMarks.via("OpenCode"), textOf(events))
        assertEquals(1, openCode.calls)
        assertEquals(0, claude.calls)
    }

    @Test
    fun openCodeChoiceWithoutRepositoryFailsInsteadOfUsingClaude() {
        val claude = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = FakeFree(emptyMap()))

        val failure = runCatching { replyOf(repo, settings().copy(engine = AppSettings.ENGINE_OPENCODE)) }.exceptionOrNull()

        assertNotNull(failure)
        assertEquals(0, claude.calls)
    }

    @Test
    fun providerWithoutKeyFailsInsteadOfUsingClaude() {
        val claude = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = FakeFree(emptyMap()))

        val failure = runCatching { replyOf(repo, settings(keys = emptyMap()).copy(engine = FreeProvider.GEMINI.name)) }
            .exceptionOrNull()

        assertNotNull(failure)
        assertEquals(0, claude.calls)
    }

    private fun hang(onCancel: () -> Unit = {}): Flow<StreamEvent> = flow {
        try {
            awaitCancellation()
        } finally {
            onCancel()
        }
    }

    private fun timed(free: FakeFree, claude: FakeClaude) = RoutingAssistantRepository(
        anthropicApi = claude,
        claudeCode = claude,
        free = free,
        firstTextTimeoutMs = 200,
    )

    @Test
    fun hangingProviderIsCancelledAndFallsBackToNext() {
        var cancelled = false
        val free = FakeFree(
            mapOf(
                FreeProvider.GROQ to hang { cancelled = true },
                FreeProvider.GEMINI to ok("hola"),
            ),
        )
        val claude = FakeClaude("cc")

        val events = replyOf(timed(free, claude), settings())

        assertEquals("hola" + ResponseMarks.via("Gemini"), textOf(events))
        assertEquals(listOf(FreeProvider.GROQ, FreeProvider.GEMINI), free.asked)
        assertEquals(true, cancelled)
        assertEquals(0, claude.calls)
    }

    @Test
    fun allProvidersHangingReachClaude() {
        val free = FakeFree(mapOf(FreeProvider.GROQ to hang(), FreeProvider.GEMINI to hang()))
        val claude = FakeClaude("cc")

        val events = replyOf(timed(free, claude), settings())

        assertEquals("cc", textOf(events))
        assertEquals(1, claude.calls)
    }

    @Test
    fun slowButStreamingProviderIsNotCutAndKeepsUsage() {
        val usage = StreamEvent.Usage(TokenUsage("Groq", "m", 1, 2))
        val slow = flow {
            emit(StreamEvent.TextDelta("ho"))
            delay(600)
            emit(StreamEvent.TextDelta("la"))
            emit(usage)
        }
        val free = FakeFree(mapOf(FreeProvider.GROQ to slow, FreeProvider.GEMINI to ok("nunca")))

        val events = replyOf(timed(free, FakeClaude("cc")), settings())

        assertEquals("hola" + ResponseMarks.via("Groq"), textOf(events))
        assertEquals(listOf<StreamEvent>(usage), events.filterIsInstance<StreamEvent.Usage>())
        assertEquals(listOf(FreeProvider.GROQ), free.asked)
    }

    @Test
    fun strictProviderIsNotCut() {
        val slow = flow<StreamEvent> {
            delay(600)
            emit(StreamEvent.TextDelta("tarde"))
        }
        val free = FakeFree(mapOf(FreeProvider.GROQ to slow))

        val events = replyOf(timed(free, FakeClaude("cc")), settings().copy(engine = FreeProvider.GROQ.name))

        assertEquals("tarde" + ResponseMarks.via("Groq"), textOf(events))
    }

    private var now = 0L

    private fun cooling(free: FreeProviderStream, claude: AssistantRepository = FakeClaude("cc")) =
        RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = free, clock = { now })

    /** Groq falla con [error] y Gemini responde; devuelve a quién se preguntó en el segundo mensaje. */
    private fun secondAsk(error: ChatException, waitMs: Long = 1_000, second: AppSettings = settings()): List<ChatProvider> {
        val free = FakeFree(mapOf(FreeProvider.GROQ to flow { throw error }, FreeProvider.GEMINI to ok("hola")))
        val repo = cooling(free)
        replyOf(repo, settings())
        free.asked.clear()
        now += waitMs
        replyOf(repo, second)
        return free.asked
    }

    private val both = listOf(FreeProvider.GROQ, FreeProvider.GEMINI)
    private val onlyGemini = listOf(FreeProvider.GEMINI)

    @Test
    fun failedProviderIsSkippedUntilCooldownExpires() {
        for (error in listOf(
            ChatException(AppError.RateLimited),
            ChatException(AppError.InvalidApiKey),
            ChatException(AppError.Server("HTTP 429: x"), httpStatus = 429),
            ChatException(AppError.Server("HTTP 503"), httpStatus = 503),
            ChatException(AppError.Network),
        )) {
            assertEquals(onlyGemini, secondAsk(error))
            assertEquals(both, secondAsk(error, waitMs = ProviderCooldown.AUTH_MS))
        }
    }

    @Test
    fun retryAfterSetsTheRateLimitCooldown() {
        val error = ChatException(AppError.RateLimited, httpStatus = 429, retryAfterSeconds = 120)

        assertEquals(onlyGemini, secondAsk(error, waitMs = 119_000))
        assertEquals(both, secondAsk(error, waitMs = 120_000))
    }

    @Test
    fun offlineCooldownIsShort() {
        assertEquals(both, secondAsk(ChatException(AppError.Network), waitMs = ProviderCooldown.NETWORK_MS))
    }

    @Test
    fun requestSpecificErrorsDoNotCoolDown() {
        assertEquals(both, secondAsk(ChatException(AppError.Server("HTTP 400"), httpStatus = 400)))
        assertEquals(both, secondAsk(ChatException(AppError.Server("respuesta vacía"))))
    }

    @Test
    fun changedKeyEndsTheCooldown() {
        val newKey = settings(keys = mapOf(FreeProvider.GROQ to "nueva", FreeProvider.GEMINI to "k2"))

        assertEquals(both, secondAsk(ChatException(AppError.InvalidApiKey), second = newKey))
    }

    @Test
    fun hangingProviderIsSkippedOnTheNextMessage() {
        val free = FakeFree(mapOf(FreeProvider.GROQ to hang(), FreeProvider.GEMINI to ok("hola")))
        val repo = timed(free, FakeClaude("cc"))

        replyOf(repo, settings())
        replyOf(repo, settings())

        assertEquals(both + FreeProvider.GEMINI, free.asked)
    }

    @Test
    fun chosenProviderIsNeverSkippedAndItsSuccessClearsTheCooldown() {
        var broken = true
        val groq = flow {
            if (broken) throw ChatException(AppError.RateLimited)
            emit(StreamEvent.TextDelta("ya"))
        }
        val free = FakeFree(mapOf(FreeProvider.GROQ to groq, FreeProvider.GEMINI to ok("hola")))
        val repo = cooling(free)
        replyOf(repo, settings())
        broken = false
        free.asked.clear()

        replyOf(repo, settings().copy(engine = FreeProvider.GROQ.name))
        replyOf(repo, settings())

        assertEquals(listOf(FreeProvider.GROQ, FreeProvider.GROQ), free.asked)
    }

    @Test
    fun allCoolingGoesToClaude() {
        val free = FakeFree(emptyMap())
        val claude = FakeClaude("cc")
        val repo = cooling(free, claude)
        replyOf(repo, settings())
        free.asked.clear()

        assertEquals("cc", textOf(replyOf(repo, settings())))
        assertEquals(emptyList<FreeProvider>(), free.asked)
    }

    @Test
    fun allCoolingWithoutClaudeTriesThemAnyway() {
        var broken = true
        val groq = flow {
            if (broken) throw ChatException(AppError.RateLimited)
            emit(StreamEvent.TextDelta("ya"))
        }
        val noClaude = object : AssistantRepository {
            override fun streamReply(
                settings: AppSettings,
                history: List<ChatMessage>,
                userText: String,
                attachments: List<Attachment>,
            ): Flow<StreamEvent> = failBefore(AppError.LinuxMissing)
        }
        val free = FakeFree(mapOf(FreeProvider.GROQ to groq))
        val repo = cooling(free, noClaude)
        val onlyGroq = settings(keys = mapOf(FreeProvider.GROQ to "k1"))
        runCatching { replyOf(repo, onlyGroq) }
        broken = false

        assertEquals("ya" + ResponseMarks.via("Groq"), textOf(replyOf(repo, onlyGroq)))
    }

    @Test
    fun autoCustomProviderRestsAfterFailingAndComesBackWhenEdited() {
        val custom = CustomProvider("u1", "Mi IA", "https://api.example.com/v1", "m", "k", auto = true)
        val free = FakeFree(mapOf(custom to failBefore(AppError.RateLimited)))
        val repo = cooling(free)
        val config = settings(keys = emptyMap()).copy(customProviders = listOf(custom))

        replyOf(repo, config)
        replyOf(repo, config)
        assertEquals(listOf<ChatProvider>(custom), free.asked)

        replyOf(repo, config.copy(customProviders = listOf(custom.copy(model = "otro"))))
        assertEquals(2, free.asked.size)
    }

    /** Guarda el prompt de sistema que recibió cada proveedor. */
    private class PromptSpy(private val reply: Flow<StreamEvent>) : FreeProviderStream {
        val prompts = mutableMapOf<ChatProvider, String>()

        override fun stream(
            provider: ChatProvider,
            settings: AppSettings,
            history: List<ChatMessage>,
            userText: String,
            attachments: List<Attachment>,
        ): Flow<StreamEvent> {
            prompts[provider] = settings.systemPrompt
            return reply
        }
    }

    private val guided = "base\n\n" + QwenGuide.wrap("Esta persona es nueva")

    @Test
    fun qwenGuideIsHiddenFromEveryProviderExceptLocal() {
        val spy = PromptSpy(ok("hola"))
        val claude = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = spy)
        replyOf(repo, settings().copy(systemPrompt = guided))
        assertEquals("base", spy.prompts[FreeProvider.GROQ])
    }

    @Test
    fun qwenGuideStaysForLocal() {
        val spy = PromptSpy(ok("hola"))
        val claude = FakeClaude("cc")
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = spy)
        replyOf(repo, settings(keys = mapOf(FreeProvider.LOCAL to "k")).copy(systemPrompt = guided, engine = FreeProvider.LOCAL.name))
        assertEquals(guided, spy.prompts[FreeProvider.LOCAL])
    }

    @Test
    fun hideQwenGuideOnlyTouchesPromptsWithTheBlock() {
        val plain = AppSettings(systemPrompt = "base")
        assertEquals(true, hideQwenGuide(plain) === plain)
        assertEquals("base", hideQwenGuide(plain.copy(systemPrompt = guided)).systemPrompt)
    }

    @Test
    fun withoutInternetNoCloudAiIsAskedAndTheUserIsToldWhatStillWorks() {
        val claude = FakeClaude("nube")
        val free = FakeFree(mapOf(FreeProvider.GROQ to ok("groq")))
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = free, online = { false })
        val text = textOf(replyOf(repo, settings(apiKey = "sk-ant-demo")))
        assertEquals(0, claude.calls)
        assertEquals(emptyList<ChatProvider>(), free.asked)
        assertEquals(true, text.contains("No tengo internet"))
        assertEquals(true, text.contains("alarmas"))
    }

    @Test
    fun withInternetTheRouteIsUnchanged() {
        val claude = FakeClaude("nube")
        val free = FakeFree(mapOf(FreeProvider.GROQ to ok("groq")))
        val repo = RoutingAssistantRepository(anthropicApi = claude, claudeCode = claude, free = free, online = { true })
        assertEquals(true, textOf(replyOf(repo, settings())).startsWith("groq"))
    }
}
