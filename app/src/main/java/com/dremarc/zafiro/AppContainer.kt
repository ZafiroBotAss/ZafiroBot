package com.dremarc.zafiro

import com.dremarc.zafiro.mods.ModRegistry
import com.dremarc.zafiro.mods.ModRepository
import com.dremarc.zafiro.mods.ModStore
import com.dremarc.zafiro.i18n.LanguageManager
import com.dremarc.zafiro.data.backup.BackupManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.dremarc.zafiro.data.claudecode.ClaudeCodeAssistantRepository
import com.dremarc.zafiro.data.freeai.OpenAiCompatibleClient
import com.dremarc.zafiro.data.imagegen.PollinationsImageGenerator
import com.dremarc.zafiro.data.linux.LinuxEnvironment
import com.dremarc.zafiro.data.linux.ProotLinuxEnvironment
import com.dremarc.zafiro.data.local.AppDatabase
import com.dremarc.zafiro.data.local.RoomConversationRepository
import com.dremarc.zafiro.data.media.AndroidMediaRepository
import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.agent.FileAuditLog
import com.dremarc.zafiro.agent.FileLedgerStore
import com.dremarc.zafiro.agent.OnceLedger
import com.dremarc.zafiro.reminders.ReminderRuntime
import com.dremarc.zafiro.reminders.ReminderService
import com.dremarc.zafiro.data.messaging.MessageSender
import com.dremarc.zafiro.data.messaging.TelegramConfig
import com.dremarc.zafiro.data.messaging.TelegramMessageSender
import com.dremarc.zafiro.data.remote.AnthropicAssistantRepository
import com.dremarc.zafiro.data.radar.RadarController
import com.dremarc.zafiro.data.opencode.OpenCodeAssistantRepository
import com.dremarc.zafiro.data.routing.RoutingAssistantRepository
import com.dremarc.zafiro.data.settings.EncryptedSettingsStore
import com.dremarc.zafiro.data.update.AppUpdater
import com.dremarc.zafiro.data.whatsapp.WhatsAppController
import com.dremarc.zafiro.domain.imagegen.ImageGenerator
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.repository.ConversationRepository
import com.dremarc.zafiro.domain.repository.MediaRepository
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.ui.terminal.TerminalSessionStore
import java.io.File
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import com.dremarc.zafiro.data.linux.terminalKeys
import com.dremarc.zafiro.data.usage.UsageLog
import com.dremarc.zafiro.data.usage.UsageStore
import com.dremarc.zafiro.data.usage.tracked
import com.dremarc.zafiro.data.claudecode.McpDiscovery
import com.dremarc.zafiro.data.extensions.ExtensionsRepository
import com.dremarc.zafiro.data.extensions.ExtensionsStore
import com.dremarc.zafiro.voice.NoOpPhoneControl
import com.dremarc.zafiro.voice.PhoneControl
import com.dremarc.zafiro.voice.VoiceController

/** Manual composition root: creates the data layer once and hands it to the ViewModels. */
class AppContainer(context: Context) {

    // Streaming responses can be quiet for a while, so the read timeout is generous.
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val languages = LanguageManager(context.applicationContext, httpClient)

    private val database = AppDatabase.create(context)

    val settingsRepository: SettingsRepository = EncryptedSettingsStore(context)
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
    val reminders: ReminderService = ReminderRuntime.get(context.applicationContext, actionGate)
    val conversationRepository: ConversationRepository = RoomConversationRepository(database)
    val assistantRepository: AssistantRepository by lazy {
        RoutingAssistantRepository(
            anthropicApi = AnthropicAssistantRepository(httpClient),
            claudeCode = ClaudeCodeAssistantRepository(proot) { extensions.data.value },
            free = OpenAiCompatibleClient(httpClient),
            openCode = OpenCodeAssistantRepository(proot),
        )
    }
    val imageGenerator: ImageGenerator = PollinationsImageGenerator(httpClient)
    val updater = AppUpdater(context.applicationContext, httpClient)
    val mediaRepository: MediaRepository = AndroidMediaRepository(context.applicationContext)

    private val proot = ProotLinuxEnvironment(context, httpClient)
    val usage: UsageLog = UsageStore(context.applicationContext)
    val extensions: ExtensionsRepository by lazy { ExtensionsStore(context.applicationContext) }
    val mcpDiscovery = McpDiscovery(proot)
    val linuxEnvironment: LinuxEnvironment = proot
    val terminalSessions = TerminalSessionStore(context.applicationContext, linuxEnvironment) {
        terminalKeys(settingsRepository.settings.value)
    }
    val radar = RadarController(context.applicationContext, httpClient) { ClaudeCodeAssistantRepository(proot).tracked(usage) }
    val whatsApp = WhatsAppController(context.applicationContext) { ClaudeCodeAssistantRepository(proot).tracked(usage) }
    /** Control del teléfono (accesibilidad); el integrador asigna aquí la implementación real. */
    @Volatile var phoneControl: PhoneControl = NoOpPhoneControl
    val mods: ModRepository by lazy { ModStore(context.applicationContext) }
    val modRegistry = ModRegistry { mods.state.value }
    val voice: VoiceController by lazy {
        VoiceController(context.applicationContext, assistantRepository, settingsRepository, { phoneControl }, mods = modRegistry, reminders = reminders)
    }
    val backup = BackupManager(context.applicationContext, conversationRepository, settingsRepository, radar)
}
