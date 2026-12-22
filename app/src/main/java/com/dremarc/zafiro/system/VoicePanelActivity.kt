package com.dremarc.zafiro.system

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.ui.theme.ZafiroTheme
import com.dremarc.zafiro.ui.voice.VoicePanel
import com.dremarc.zafiro.wake.WakePause
import com.dremarc.zafiro.wake.WakeWord
import com.dremarc.zafiro.wake.WakeWordService

class VoicePanelActivity : ComponentActivity() {
    /** Abierto al decir «Zafiro»: conversación manos libres. */
    private val handsFree = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Botón de encendido o mosaico con el teléfono bloqueado: el panel aparece y pide desbloquear.
        QuickAccess.showOverLockScreen(this)
<<<<<<< HEAD
        // Mientras el panel está abierto, la escucha de «Zafiro» suelta el micrófono.
        WakeWordService.panelAlive = true
        WakeWord.pause(WakePause.PANEL)
        WakeWordService.clearOpenNotification(this)
        handsFree.value = intent.getBooleanExtra(AssistantEntry.EXTRA_HANDS_FREE, false)
=======
>>>>>>> origin/main
        val container = (application as ZafiroApplication).container
        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
            ZafiroTheme(darkTheme = settings.darkTheme, tintSystemBars = false) {
                VoicePanel(controller = container.voice, onDismiss = ::finish, handsFree = handsFree.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(AssistantEntry.EXTRA_HANDS_FREE, false)) handsFree.value = true
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        finish()
    }

    override fun onDestroy() {
        WakeWordService.panelAlive = false
        WakeWord.resume(WakePause.PANEL)
        super.onDestroy()
    }
}
