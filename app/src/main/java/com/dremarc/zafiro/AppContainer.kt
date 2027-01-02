package com.dremarc.zafiro

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.agent.FileAuditLog
import com.dremarc.zafiro.agent.FileLedgerStore
import com.dremarc.zafiro.agent.OnceLedger
import com.dremarc.zafiro.data.backup.BackupManager
import com.dremarc.zafiro.data.claudecode.ClaudeCodeAssistantRepository
import com.dremarc.zafiro.data.claudecode.McpDiscovery
import com.dremarc.zafiro.data.extensions.ExtensionsRepository
import com.dremarc.zafiro.data.extensions.ExtensionsStore
import com.dremarc.zafiro.data.freeai.LocalNotesStream
import com.dremarc.zafiro.data.localai.LocalAi
import com.dremarc.zafiro.data.localai.WebEscalation
import com.dremarc.zafiro.data.localai.WebNeed
import com.dremarc.zafiro.domain.model.NativeLocal
import com.dremarc.zafiro.phonecontext.PhoneSnapshot
import com.dremarc.zafiro.data.freeai.OpenAiCompatibleClient
import com.dremarc.zafiro.data.imagegen.PollinationsImageGenerator
import com.dremarc.zafiro.data.linux.LinuxEnvironment
import com.dremarc.zafiro.data.linux.ProotLinuxEnvironment
import com.dremarc.zafiro.data.linux.terminalKeys
import com.dremarc.zafiro.data.local.AppDatabase
import com.dremarc.zafiro.data.local.RoomConversationRepository
import com.dremarc.zafiro.data.media.AndroidMediaRepository
import com.dremarc.zafiro.data.messaging.MessageSender
import com.dremarc.zafiro.data.messaging.TelegramConfig
import com.dremarc.zafiro.data.messaging.TelegramMessageSender
import com.dremarc.zafiro.data.opencode.OpenCodeAssistantRepository
import com.dremarc.zafiro.data.radar.RadarController
import com.dremarc.zafiro.data.remote.AnthropicAssistantRepository
import com.dremarc.zafiro.data.routing.RoutingAssistantRepository
import com.dremarc.zafiro.data.settings.EncryptedSettingsStore
import com.dremarc.zafiro.data.settings.VoiceKeyStore
import com.dremarc.zafiro.data.whatsapp.voice.voiceSnapshot
import com.dremarc.zafiro.data.update.AppUpdater
import com.dremarc.zafiro.data.usage.UsageLog
import com.dremarc.zafiro.data.usage.UsageStore
import com.dremarc.zafiro.data.usage.tracked
import com.dremarc.zafiro.data.voice.CloudKeys
import com.dremarc.zafiro.data.voice.SpeechVoice
import com.dremarc.zafiro.data.voice.VoiceAddon
import com.dremarc.zafiro.data.voice.VoiceSpeaker
import com.dremarc.zafiro.data.whatsapp.WhatsAppController
import com.dremarc.zafiro.domain.imagegen.ImageGenerator
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.repository.ConversationRepository
import com.dremarc.zafiro.domain.repository.MediaRepository
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.i18n.LanguageManager
import com.dremarc.zafiro.mods.ModRegistry
import com.dremarc.zafiro.mods.ModRepository
import com.dremarc.zafiro.mods.ModStore
import com.dremarc.zafiro.reminders.PendingTask
import com.dremarc.zafiro.reminders.ReminderResult
import com.dremarc.zafiro.reminders.ReminderRuntime
import com.dremarc.zafiro.reminders.ReminderService
import com.dremarc.zafiro.reminders.TaskStatus
import com.dremarc.zafiro.ui.terminal.TerminalSessionStore
import com.dremarc.zafiro.voice.NoOpPhoneControl
import com.dremarc.zafiro.voice.PhoneControl
import com.dremarc.zafiro.voice.VoiceController
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/** Manual composition root: creates the data layer once and hands it to the ViewModels. */
class AppContainer(context: Context) {

    /** Guía de bienvenida. Va PRIMERO: mira si la base de datos y los ajustes ya existían antes de abrirlos. */
    val welcome = com.dremarc.zafiro.data.welcome.WelcomeStore(context.applicationContext)

    // Streaming responses can be quiet for a while, so the read timeout is generous.
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val languages = LanguageManager(context.applicationContext, httpClient)

    private val database = AppDatabase.create(context)

    private val settingsStore = EncryptedSettingsStore(context)
    val settingsRepository: SettingsRepository = settingsStore
    val voiceKeys: VoiceKeyStore = settingsStore

    private val appContext = context.applicationContext
    val voiceAddon = VoiceAddon(appContext)

    fun voiceSpeaker(voice: SpeechVoice): VoiceSpeaker = VoiceSpeaker(appContext, voice, voiceAddon) {
        CloudKeys(settingsRepository.settings.value.freeAi[FreeProvider.GEMINI]?.apiKeys.orEmpty(), voiceKeys.elevenLabsKey)
    }
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val notifyUser: (String) -> Unit = { text ->
        Handler(Looper.getMainLooper()).post { Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show() }
    }
    val messageSender: MessageSender = TelegramMessageSender(httpClient) { TelegramConfig.from(settingsRepository.settings.value) }
    val actionGate: ActionGate = File(context.filesDir, "agent").let { dir ->
        ActionGate(
            OnceLedger(FileLedgerStore(File(dir, "ledger.json"))).also { it.recover() },
            FileAuditLog(File(dir, "audit.jsonl")),
        )
    }
    /** Aprende «oído → querido» de un dictado que el usuario editó. Solo en el teléfono. */
    val learnTranscript: (String, String) -> Unit = { dictated, edited ->
        com.dremarc.zafiro.data.voice.TranscriptStore.get(appContext).learn(dictated, edited)
    }
    val reminders: ReminderService = ReminderRuntime.get(context.applicationContext, actionGate)
    val conversationRepository: ConversationRepository = RoomConversationRepository(database)
    val assistantRepository: AssistantRepository by lazy {
        RoutingAssistantRepository(
            anthropicApi = AnthropicAssistantRepository(httpClient, connections::forApi, connections::canvasContext),
            claudeCode = ClaudeCodeAssistantRepository(proot, connections::forClaudeCode),
            free = LocalNotesStream(
                OpenAiCompatibleClient(httpClient),
                recall = { noteMemory.recall(it) },
                // Mensajes de WhatsApp guardados: solo si el interruptor está encendido y solo en la rama LOCAL.
                whatsapp = { question -> whatsApp.localContext(question) },
                phone = { request, previous ->
                    if (NativeLocal.engine != null && LocalAi.shared(appContext).state.value.phoneData) {
                        localPhone.snapshot(request, previous, toolsActive = false)
                    } else {
                        PhoneSnapshot.EMPTY
                    }
                },
            ),
            openCode = OpenCodeAssistantRepository(proot),
            clock = SystemClock::elapsedRealtime,
            // Sin internet no se prueba ninguna IA en la nube.
            online = { com.dremarc.zafiro.data.net.OnlineState.get(appContext).isOnline() },
            web = object : WebEscalation {
                private val local get() = LocalAi.shared(appContext)
                override fun wanted(userText: String) =
                    NativeLocal.engine != null && local.state.value.webAnswers && WebNeed.matches(userText)
                override fun online() = local.isOnline()
            },
        )
    }
    private val localPhone by lazy {
        com.dremarc.zafiro.phonecontext.AndroidPhoneContext(
            appContext,
            com.dremarc.zafiro.phonecontext.LocalOnlyContextSettings(contextSettings),
            reminders, { radar.data.value }, memoryService,
        )
    }
    val memorySettings: com.dremarc.zafiro.memory.MemorySettingsStore =
        com.dremarc.zafiro.memory.FileMemorySettingsStore(File(context.filesDir, "memory/settings.json"))
    val memoryService = com.dremarc.zafiro.memory.MemoryService(
        com.dremarc.zafiro.memory.RoomMemoryRepository(database),
        memorySettings,
    )
    private var vaultCache: Pair<String, com.dremarc.zafiro.vault.VaultAccess>? = null
    private val vaultProvider: () -> com.dremarc.zafiro.vault.VaultAccess? = {
        val uri = memorySettings.load().vaultUri
        when {
            uri.isBlank() -> null
            vaultCache?.first == uri -> vaultCache?.second
            else -> com.dremarc.zafiro.vault.DocumentTreeVault(context.applicationContext, android.net.Uri.parse(uri))
                .also { vaultCache = uri to it }
        }
    }
    private val pendingPort = object : com.dremarc.zafiro.vault.PendingPort {
        private fun PendingTask.toApp() = com.dremarc.zafiro.vault.AppTask(
            id,
            com.dremarc.zafiro.vault.TaskFields(title, dueAt, repeat, status == TaskStatus.DONE),
        )

        override fun all() = reminders.all().map { it.toApp() }
        override fun get(id: String) = reminders.get(id)?.toApp()
        override suspend fun create(fields: com.dremarc.zafiro.vault.TaskFields): String? =
            (reminders.add(fields.title, dueAt = fields.dueAt, repeat = fields.repeat) as? ReminderResult.Created)?.task?.id

        override fun edit(id: String, fields: com.dremarc.zafiro.vault.TaskFields): Boolean =
            if (fields.done) reminders.done(id) != null else reminders.edit(id, fields.title, fields.dueAt, fields.repeat) != null

        override fun delete(id: String) = reminders.delete(id)
    }
    val vaultSync = com.dremarc.zafiro.vault.VaultSync(
        vaultProvider = vaultProvider,
        gate = actionGate,
        settings = memorySettings,
        memory = memoryService,
        repository = com.dremarc.zafiro.memory.RoomMemoryRepository(database),
        pending = pendingPort,
        conversations = conversationRepository,
        state = com.dremarc.zafiro.vault.FilePendingStateStore(File(context.filesDir, "memory/pending-sync.json")),
        scope = appScope,
    )
    val noteMemory: com.dremarc.zafiro.vault.NoteMemory = com.dremarc.zafiro.vault.NoteMemory(
        vaultProvider,
        memorySettings,
        com.dremarc.zafiro.data.local.RoomNoteIndex(com.dremarc.zafiro.data.local.NoteIndexDatabase.create(context.applicationContext)),
        actionGate,
    )
    val chatMemory: com.dremarc.zafiro.memory.ChatMemory =
        com.dremarc.zafiro.memory.DefaultChatMemory(memoryService, vaultSync, appScope, noteMemory)

    init {
        ReminderRuntime.createdListener = { welcome.complete(com.dremarc.zafiro.domain.welcome.WelcomeStep.REMINDER) }
        ReminderRuntime.changeListener = { vaultSync.notePendingChanged() }
        appScope.launch {
            // Miniaturas de fotos que ya no pertenecen a ningún mensaje (solo las de más de 24 h).
            runCatching {
                val repo = conversationRepository as? com.dremarc.zafiro.data.local.RoomConversationRepository
                if (repo != null) com.dremarc.zafiro.data.media.AndroidThumbnails.store(context.applicationContext).sweep(repo.referencedThumbKeys())
            }
            runCatching { memoryService.archiveStale() }
            runCatching { vaultSync.syncAll() }
            runCatching { noteMemory.refresh(force = true) }
        }
    }

    val contextSettings: com.dremarc.zafiro.phonecontext.ContextSettingsStore =
        com.dremarc.zafiro.phonecontext.FileContextSettingsStore(File(context.filesDir, "context/settings.json"))
    val phoneContext: com.dremarc.zafiro.phonecontext.PhoneContextSource by lazy {
        com.dremarc.zafiro.phonecontext.AndroidPhoneContext(
            context.applicationContext, contextSettings, reminders, { radar.data.value }, memoryService,
        )
    }

    init {
        // El resumen de la mañana suma el clima del Radar si se leyó hace poco.
        ReminderRuntime.weather = {
            radar.data.value.briefing
                ?.takeIf { System.currentTimeMillis() - it.updatedAt < WEATHER_MAX_AGE_MILLIS }
                ?.weather
        }
    }

    val imageGenerator: ImageGenerator = PollinationsImageGenerator(httpClient)
    val updater = AppUpdater(context.applicationContext, httpClient)
    val mediaRepository: MediaRepository = AndroidMediaRepository(context.applicationContext)

    private val proot = ProotLinuxEnvironment(context, httpClient)
    val usage: UsageLog = UsageStore(context.applicationContext)
    val extensions: ExtensionsRepository by lazy { ExtensionsStore(context.applicationContext) }
    val mcpDiscovery = McpDiscovery(proot)
    /** Pantalla Conexiones: servidores MCP remotos (Google Drive, Tasks...) y Canvas para la API de Claude. */
    val connections: com.dremarc.zafiro.data.connections.ConnectionsController by lazy {
        com.dremarc.zafiro.data.connections.ConnectionsController(
            extensions = extensions,
            canvasSettings = com.dremarc.zafiro.data.connections.CanvasStore(context.applicationContext),
            mcp = com.dremarc.zafiro.data.connections.RemoteMcpClient(httpClient),
            oauth = com.dremarc.zafiro.data.connections.McpOAuthFlow(httpClient),
            canvas = com.dremarc.zafiro.data.connections.CanvasClient(httpClient),
            scope = appScope,
            notify = notifyUser,
        )
    }
    val linuxEnvironment: LinuxEnvironment = proot
    val terminalSessions = TerminalSessionStore(context.applicationContext, linuxEnvironment) {
        terminalKeys(settingsRepository.settings.value)
    }
    val radar = RadarController(context.applicationContext, httpClient) { ClaudeCodeAssistantRepository(proot).tracked(usage) }
    val whatsApp = WhatsAppController(context.applicationContext, claudeCode = { ClaudeCodeAssistantRepository(proot).tracked(usage) })
    /** Control del teléfono (accesibilidad); el integrador asigna aquí la implementación real. */
    @Volatile var phoneControl: PhoneControl = NoOpPhoneControl
    val mods: ModRepository by lazy { ModStore(context.applicationContext) }
    val modRegistry = ModRegistry { mods.state.value }
    /** Lo que la voz hace sin IA ni internet: hora y cuentas, cronómetro, WhatsApp guardado y el último Radar. */
    val offlineServices: com.dremarc.zafiro.voice.offline.OfflineServices by lazy {
        val answers = com.dremarc.zafiro.voice.local.LocalAnswerService(
            context.applicationContext,
            contextSettings,
            readEvents = { now, zone -> (phoneContext as com.dremarc.zafiro.phonecontext.AndroidPhoneContext).events(now, zone) },
            notes = com.dremarc.zafiro.voice.local.NoteMemoryTools(noteMemory),
        )
        com.dremarc.zafiro.voice.offline.OfflineServices(
            online = { com.dremarc.zafiro.data.net.OnlineState.get(context.applicationContext).isOnline() },
            localAnswer = { question -> answers.ask(question).text },
            whatsApp = { command ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.dremarc.zafiro.data.whatsapp.voice.WhatsAppVoiceReader.answer(
                        command,
                        whatsApp.voiceSnapshot(),
                    )
                }
            },
            savedBriefing = { radar.data.value.briefing },
        )
    }
    private val voiceLazy = lazy {
        VoiceController(context.applicationContext, assistantRepository, settingsRepository, { phoneControl }, mods = modRegistry, reminders = reminders, phoneContext = phoneContext, speaker = ::voiceSpeaker, onStep = welcome::complete, welcome = welcome, offline = offlineServices)
    }
    val voice: VoiceController by voiceLazy

    /** El asistente de voz si ya existe, sin crearlo (crearlo debe hacerse en el hilo principal). */
    fun voiceIfCreated(): VoiceController? = if (voiceLazy.isInitialized()) voiceLazy.value else null
    val backup = BackupManager(context.applicationContext, conversationRepository, settingsRepository, radar)
}

/** El clima del Radar entra en el resumen solo si se leyó hace menos de 12 horas. */
private const val WEATHER_MAX_AGE_MILLIS = 12 * 60 * 60 * 1000L
