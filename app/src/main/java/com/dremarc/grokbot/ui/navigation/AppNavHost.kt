package com.dremarc.grokbot.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dremarc.grokbot.AppContainer
import com.dremarc.grokbot.ui.chat.ChatScreen
import com.dremarc.grokbot.ui.chat.ChatViewModel
import com.dremarc.grokbot.ui.common.viewModelFactoryOf
import com.dremarc.grokbot.ui.radar.RadarScreen
import com.dremarc.grokbot.ui.settings.SettingsScreen
import com.dremarc.grokbot.ui.terminal.TerminalScreen
import com.dremarc.grokbot.ui.settings.SettingsViewModel
import com.dremarc.grokbot.ui.update.UpdateSection

private object Routes {
    const val CHAT = "chat"
    const val SETTINGS = "settings"
    const val TERMINAL = "terminal"
    const val RADAR = "radar"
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
                    )
                },
            )
            ChatScreen(
                viewModel = viewModel,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenTerminal = { navController.navigate(Routes.TERMINAL) },
                onOpenRadar = { navController.navigate(Routes.RADAR) },
            )
        }

        composable(Routes.RADAR) {
            RadarScreen(radar = container.radar, onBack = { navController.popBackStack() })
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
                onBack = { navController.popBackStack() },
            )
        }
    }
}
