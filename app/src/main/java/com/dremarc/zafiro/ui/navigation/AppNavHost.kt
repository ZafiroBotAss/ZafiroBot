package com.dremarc.zafiro.ui.navigation

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.settings.LanguageSection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dremarc.zafiro.data.linux.AiTool
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dremarc.zafiro.AppContainer
import com.dremarc.zafiro.ui.chat.ChatScreen
import com.dremarc.zafiro.ui.chat.ChatViewModel
import com.dremarc.zafiro.ui.common.viewModelFactoryOf
import com.dremarc.zafiro.domain.welcome.WelcomeTask
import com.dremarc.zafiro.ui.radar.RadarScreen
import com.dremarc.zafiro.ui.settings.BackupSection
import com.dremarc.zafiro.ui.settings.SettingsScreen
import com.dremarc.zafiro.ui.terminal.TerminalScreen
import com.dremarc.zafiro.ui.settings.SettingsViewModel
import com.dremarc.zafiro.ui.update.UpdateSection
import com.dremarc.zafiro.ui.whatsapp.WhatsAppScreen
import com.dremarc.zafiro.ui.usage.UsageScreen
import com.dremarc.zafiro.ui.extensions.ExtensionsScreen
import com.dremarc.zafiro.ui.mods.ModsScreen
import com.dremarc.zafiro.ui.pending.PendingScreen
import com.dremarc.zafiro.ui.messaging.VoiceMessageScreen
import com.dremarc.zafiro.ui.messaging.VoiceMessageViewModel
import com.dremarc.zafiro.ui.voice.VoicePanel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavHostController
import com.dremarc.zafiro.ui.chat.ConversationsScreen
import com.dremarc.zafiro.ui.home.HomeScreen
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.ui.chat.components.WhatsAppActions
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private object Routes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val CONVERSATIONS = "conversations"
    const val SETTINGS = "settings"
    const val TERMINAL = "terminal"
    const val RADAR = "radar"
    const val WHATSAPP = "whatsapp"
    const val USAGE = "usage"
    const val EXTENSIONS = "extensions"
    const val MODS = "mods"
    const val MESSAGES = "messages"
    const val PENDING = "pending"
    const val MEMORY = "memory"
    const val CONNECTIONS = "connections"
}

private fun ArenaTab.route(): String = when (this) {
    ArenaTab.Home -> Routes.HOME
    ArenaTab.Chat -> Routes.CHAT
    ArenaTab.Radar -> Routes.RADAR
    ArenaTab.Terminal -> Routes.TERMINAL
    ArenaTab.Settings -> Routes.SETTINGS
}

private fun tabOf(route: String?): ArenaTab? = ArenaTab.entries.firstOrNull { it.route() == route }

private fun NavHostController.selectTab(tab: ArenaTab) {
    navigate(tab.route()) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun AppNavHost(container: AppContainer, voiceRequest: Int = 0) {
    val navController = rememberNavController()

    var showVoice by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(voiceRequest) {
        if (voiceRequest > 0) showVoice = true
    }

    if (showVoice) VoicePanel(controller = container.voice, onDismiss = { showVoice = false })

    val chatViewModel: ChatViewModel = viewModel(
        factory = viewModelFactoryOf {
            ChatViewModel(
                conversations = container.conversationRepository,
                assistant = container.assistantRepository,
                imageGenerator = container.imageGenerator,
                media = container.mediaRepository,
                settings = container.settingsRepository,
                usageLog = container.usage,
                chatMemory = container.chatMemory,
                phoneContext = container.phoneContext,
                activeConnections = { container.connections.active() },
                welcome = container.welcome,
            )
        },
    )

    LaunchedEffect(chatViewModel) {
        chatViewModel.phoneCommands.collect {
            container.voice.queueTyped(it)
            showVoice = true
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = tabOf(backStackEntry?.destination?.route)
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // Sin barra en la Terminal (más espacio y sin toques accidentales con el teclado)
    // ni en las subpantallas de Ajustes, que ya tienen su botón de volver.
    var settingsSubpage by rememberSaveable { mutableStateOf(false) }
    val barVisible = currentTab != null && !imeVisible && currentTab != ArenaTab.Terminal &&
        !(currentTab == ArenaTab.Settings && settingsSubpage)

    Column(Modifier.fillMaxSize().background(Arena.background)) {
        Box(
            Modifier
                .weight(1f)
                .then(if (barVisible) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(280)) },
                exitTransition = { fadeOut(tween(180)) },
                popEnterTransition = { fadeIn(tween(240)) },
                popExitTransition = { slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(220)) },
            ) {
                composable(
                    Routes.HOME,
                    enterTransition = { fadeIn(tween(220)) },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(220)) },
                    popExitTransition = { fadeOut(tween(180)) },
                ) {
                    val loadToday: suspend () -> com.dremarc.zafiro.ui.home.TodaySummary? = remember {
                        {
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    com.dremarc.zafiro.ui.home.todaySummary(
                                        container.reminders.open(),
                                        System.currentTimeMillis(),
                                        java.time.ZoneId.systemDefault(),
                                        radarAlerts = container.radar.data.value.items.map { it.title },
                                    )
                                }.getOrNull()
                            }
                        }
                    }
                    val welcome by container.welcome.state.collectAsStateWithLifecycle()
                    HomeScreen(
                        onTalk = { showVoice = true },
                        onOpenPending = { navController.navigate(Routes.PENDING) },
                        loadToday = loadToday,
                        welcome = welcome,
                        onOpenRadar = { navController.selectTab(ArenaTab.Radar) },
                        onOpenWhatsApp = { navController.navigate(Routes.WHATSAPP) },
                        onOpenUsage = { navController.navigate(Routes.USAGE) },
                        onSuggestion = { text ->
                            chatViewModel.newChat()
                            chatViewModel.onDraftChange(text)
                            chatViewModel.send()
                            navController.selectTab(ArenaTab.Chat)
                        },
                    )
                }

                composable(
                    Routes.CHAT,
                    enterTransition = { fadeIn(tween(220)) },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(220)) },
                    popExitTransition = { fadeOut(tween(180)) },
                ) {
                    val extensions by container.extensions.data.collectAsStateWithLifecycle()
                    val whatsApp by container.whatsApp.state.collectAsStateWithLifecycle()
                    ChatScreen(
                        viewModel = chatViewModel,
                        onOpenConversations = { navController.navigate(Routes.CONVERSATIONS) },
                        onOpenConnections = { navController.navigate(Routes.CONNECTIONS) },
                        onOpenVoice = { showVoice = true },
                        hasExtensions = extensions.usable,
                        isOpenCodeInstalled = { container.linuxEnvironment.isInstalled(AiTool.OPENCODE) },
                        whatsApp = WhatsAppActions(whatsApp.chats, container.whatsApp::send),
                        tasks = remember {
                            com.dremarc.zafiro.ui.chat.components.TaskActions(
                                add = { key, proposal ->
                                    val result = withContext(Dispatchers.IO) { container.reminders.addProposal(key, proposal.asPendingText) }
                                    com.dremarc.zafiro.reminders.ReminderMessages.of(result)
                                },
                                isAdded = { key -> withContext(Dispatchers.IO) { container.reminders.hasProposal(key) } },
                            )
                        },
                    )
                }

                composable(Routes.CONVERSATIONS) {
                    val backToChat = {
                        if (!navController.popBackStack(Routes.CHAT, false)) navController.selectTab(ArenaTab.Chat)
                    }
                    ConversationsScreen(
                        viewModel = chatViewModel,
                        onOpenConversation = backToChat,
                        onNewChat = backToChat,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    Routes.RADAR,
                    enterTransition = { fadeIn(tween(220)) },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(220)) },
                    popExitTransition = { fadeOut(tween(180)) },
                ) {
                    RadarScreen(
                        radar = container.radar,
                        onBack = { navController.selectTab(ArenaTab.Home) },
                        onBriefingShown = { container.welcome.complete(WelcomeTask.RADAR) },
                    )
                }

                composable(Routes.EXTENSIONS) {
                    ExtensionsScreen(
                        extensions = container.extensions,
                        discover = container.mcpDiscovery::tools,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.MESSAGES) {
                    val viewModel: VoiceMessageViewModel = viewModel(
                        factory = viewModelFactoryOf { VoiceMessageViewModel(container.messageSender, container.settingsRepository, gate = container.actionGate, sendScope = container.appScope, onOrphanResult = container.notifyUser, learn = container.learnTranscript) },
                    )
                    VoiceMessageScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { if (!navController.popBackStack(Routes.SETTINGS, false)) navController.selectTab(ArenaTab.Settings) },
                    )
                }

                composable(Routes.PENDING) {
                    PendingScreen(reminders = container.reminders, onBack = { navController.popBackStack() })
                }

                composable(Routes.MEMORY) {
                    com.dremarc.zafiro.ui.memory.MemoryScreen(
                        memory = container.memoryService,
                        settingsStore = container.memorySettings,
                        sync = container.vaultSync,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.MODS) {
                    ModsScreen(mods = container.mods, onBack = { navController.popBackStack() })
                }

                composable(Routes.CONNECTIONS) {
                    val appSettings by container.settingsRepository.settings.collectAsStateWithLifecycle()
                    com.dremarc.zafiro.ui.connections.ConnectionsScreen(
                        controller = container.connections,
                        currentModel = com.dremarc.zafiro.ui.chat.components.engineLabel(appSettings, tr("Automático")),
                        use = com.dremarc.zafiro.domain.routing.ConnectionsUse.of(appSettings),
                        onBack = { navController.popBackStack() },
                        onOpenModel = { navController.selectTab(ArenaTab.Settings) },
                        onOpenUsage = { navController.navigate(Routes.USAGE) },
                    )
                }

                composable(Routes.USAGE) {
                    UsageScreen(usage = container.usage, onBack = { navController.popBackStack() })
                }

                composable(Routes.WHATSAPP) {
                    WhatsAppScreen(whatsApp = container.whatsApp, onBack = { navController.popBackStack() })
                }

                composable(
                    Routes.TERMINAL,
                    enterTransition = { fadeIn(tween(220)) },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(220)) },
                    popExitTransition = { fadeOut(tween(180)) },
                ) {
                    TerminalScreen(
                        store = container.terminalSessions,
                        onBack = { navController.selectTab(ArenaTab.Home) },
                    )
                }

                composable(
                    Routes.SETTINGS,
                    enterTransition = { fadeIn(tween(220)) },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(220)) },
                    popExitTransition = { fadeOut(tween(180)) },
                ) {
                    val viewModel: SettingsViewModel = viewModel(
                        factory = viewModelFactoryOf { SettingsViewModel(container.settingsRepository) },
                    )
                    SettingsScreen(
                        aiContextSection = { com.dremarc.zafiro.ui.settings.AiContextSection(container.contextSettings) },
                        viewModel = viewModel,
                        updateSection = { UpdateSection(container.updater) },
                        languageSection = { LanguageSection(container.languages) },
                        backupSection = { BackupSection(container.backup, onRestored = viewModel::reload) },
                        onOpenMods = { navController.navigate(Routes.MODS) },
                        onOpenExtensions = { navController.navigate(Routes.EXTENSIONS) },
                        onOpenConnections = { navController.navigate(Routes.CONNECTIONS) },
                        onOpenMessages = { navController.navigate(Routes.MESSAGES) },
                        onOpenPending = { navController.navigate(Routes.PENDING) },
                        onOpenMemory = { navController.navigate(Routes.MEMORY) },
                        onBack = { navController.selectTab(ArenaTab.Home) },
                        onSubpageChange = { settingsSubpage = it },
                    )
                }
            }
        }
        if (barVisible && currentTab != null) {
            ArenaTabBar(
                selected = currentTab,
                onSelect = { tab -> if (tab != currentTab) navController.selectTab(tab) },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.screenMargin, vertical = Spacing.sm),
            )
        }
    }
}
