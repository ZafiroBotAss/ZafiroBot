package com.dremarc.zafiro.ui.navigation

import com.dremarc.zafiro.ui.settings.LanguageSection
import androidx.compose.runtime.Composable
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
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private object Routes {
    const val CHAT = "chat"
    const val SETTINGS = "settings"
    const val TERMINAL = "terminal"
    const val RADAR = "radar"
    const val WHATSAPP = "whatsapp"
    const val USAGE = "usage"
    const val EXTENSIONS = "extensions"
}

@Composable
fun AppNavHost(container: AppContainer) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.CHAT) {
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
            ChatScreen(
                viewModel = viewModel,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenTerminal = { navController.navigate(Routes.TERMINAL) },
                onOpenRadar = { navController.navigate(Routes.RADAR) },
                onOpenWhatsApp = { navController.navigate(Routes.WHATSAPP) },
                onOpenUsage = { navController.navigate(Routes.USAGE) },
                onOpenExtensions = { navController.navigate(Routes.EXTENSIONS) },
                hasExtensions = extensions.usable,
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
                onBack = { navController.popBackStack() },
            )
        }
    }
}
