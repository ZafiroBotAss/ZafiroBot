package com.dremarc.zafiro.system

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.ui.theme.ZafiroTheme
import com.dremarc.zafiro.ui.voice.VoicePanel

class VoicePanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Botón de encendido o mosaico con el teléfono bloqueado: el panel aparece y pide desbloquear.
        QuickAccess.showOverLockScreen(this)
        val container = (application as ZafiroApplication).container
        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
            ZafiroTheme(darkTheme = settings.darkTheme, tintSystemBars = false) {
                VoicePanel(controller = container.voice, onDismiss = ::finish)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        finish()
    }
}
