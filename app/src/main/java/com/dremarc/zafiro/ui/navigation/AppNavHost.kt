package com.dremarc.zafiro.ui.navigation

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
import com.dremarc.zafiro.ui.messaging.VoiceMessageScreen
import com.dremarc.zafiro.ui.messaging.VoiceMessageViewModel
import com.dremarc.zafiro.ui.voice.VoicePanel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import com.dremarc.zafiro.ui.chat.components.WhatsAppActions
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private object Routes {
    const val CHAT = "chat"
    const val SETTINGS = "settings"
    const val TERMINAL = "terminal"
    const val RADAR = "radar"
    const val WHATSAPP = "whatsapp"
    const val USAGE = "usage"
    const val EXTENSIONS = "extensions"
    const val MODS = "mods"
    const val MESSAGES = "messages"
}

@Composable
fun AppNavHost(container: AppContainer, voiceRequest: Int = 0) {
    val navController = rememberNavController()

    var showVoice by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(voiceRequest) {
        if (voiceRequest > 0) showVoice = true
    }

    if (showVoice) VoicePanel(controller = container.voice, onDismiss = { showVoice = false })

    // Las pantallas entran deslizando desde la derecha y salen por el mismo lado.
    NavHost(
        navController = navController,
        startDestination = Routes.CHAT,
        enterTransition = { slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(280)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(240)) },
        popExitTransition = { slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(220)) },
    ) {
        composable(Routes.CHAT) {
            val viewModel: ChatViewModel = viewModel(
                factory = viewModelFactoryOf {
                    ChatViewModel(
                        conversations = container.conversationRepository,
                        assistant = container.assistantRepository,
                        imageGenerator = container.imageGenerator,
                        media = container.mediaRepository,
                        settings = container.settingsRepository,
                        usageLog = container.usage,
                    )
                },
            )
            val extensions by container.extensions.data.collectAsStateWithLifecycle()
            val whatsApp by container.whatsApp.state.collectAsStateWithLifecycle()
            ChatScreen(
                viewModel = viewModel,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenTerminal = { navController.navigate(Routes.TERMINAL) },
                onOpenRadar = { navController.navigate(Routes.RADAR) },
                onOpenWhatsApp = { navController.navigate(Routes.WHATSAPP) },
                onOpenUsage = { navController.navigate(Routes.USAGE) },
                onOpenExtensions = { navController.navigate(Routes.EXTENSIONS) },
                onOpenVoice = { showVoice = true },
                hasExtensions = extensions.usable,
                isOpenCodeInstalled = { container.linuxEnvironment.isInstalled(AiTool.OPENCODE) },
                whatsApp = WhatsAppActions(whatsApp.chats, container.whatsApp::send),
            )
        }

        composable(Routes.RADAR) {
            RadarScreen(radar = container.radar, onBack = { navController.popBackStack() })
        }

        composable(Routes.EXTENSIONS) {
            ExtensionsScreen(
                extensions = container.extensions,
                discover = container.mcpDiscovery::tools,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.MODS) {
            ModsScreen(mods = container.mods, onBack = { navController.popBackStack() })
        }

        composable(Routes.MESSAGES) {
            val viewModel: VoiceMessageViewModel = viewModel(
                factory = viewModelFactoryOf { VoiceMessageViewModel(container.messageSender, container.settingsRepository) },
            )
            VoiceMessageScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(Routes.USAGE) {
            UsageScreen(usage = container.usage, onBack = { navController.popBackStack() })
        }

        composable(Routes.WHATSAPP) {
            WhatsAppScreen(whatsApp = container.whatsApp, onBack = { navController.popBackStack() })
        }

        composable(Routes.TERMINAL) {
            TerminalScreen(
                store = container.terminalSessions,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            val viewModel: SettingsViewModel = viewModel(
                factory = viewModelFactoryOf { SettingsViewModel(container.settingsRepository) },
            )
            SettingsScreen(
                viewModel = viewModel,
                updateSection = { UpdateSection(container.updater) },
                languageSection = { LanguageSection(container.languages) },
                backupSection = { BackupSection(container.backup, onRestored = viewModel::reload) },
                onOpenMods = { navController.navigate(Routes.MODS) },
                onOpenMessages = { navController.navigate(Routes.MESSAGES) },
                onBack = { navController.popBackStack() },
            )
        }
    }
}
