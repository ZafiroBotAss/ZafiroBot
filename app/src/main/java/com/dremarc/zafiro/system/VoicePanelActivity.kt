package com.dremarc.zafiro.system

import android.app.KeyguardManager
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
    private val resume = mutableStateOf(false)

    /** Con el teléfono bloqueado no se compone el panel: ni escucha, ni ejecuta, ni habla. */
    private val unlocked = mutableStateOf(false)
    private var asking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Botón de encendido o mosaico con el teléfono bloqueado: aparece y pide desbloquear.
        QuickAccess.showOverLockScreen(this)
        unlocked.value = !isLocked()
        // Mientras el panel está abierto, la escucha de «Zafiro» suelta el micrófono.
        WakeWordService.panelAlive = true
        WakeWord.pause(WakePause.PANEL)
        WakeWordService.clearOpenNotification(this)
        handsFree.value = intent.getBooleanExtra(AssistantEntry.EXTRA_HANDS_FREE, false)
        resume.value = intent.getBooleanExtra(AssistantEntry.EXTRA_RESUME, false)
        val container = (application as ZafiroApplication).container
        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
            ZafiroTheme(darkTheme = settings.darkTheme, tintSystemBars = false) {
                if (unlocked.value) {
                    VoicePanel(controller = container.voice, onDismiss = ::finish, handsFree = handsFree.value, resume = resume.value)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(AssistantEntry.EXTRA_HANDS_FREE, false)) handsFree.value = true
        if (intent.getBooleanExtra(AssistantEntry.EXTRA_RESUME, false)) resume.value = true
        // Llamado otra vez con el teléfono vuelto a bloquear.
        if (isLocked()) lockPanel()
    }

    override fun onResume() {
        super.onResume()
        // Con el panel a la vista Android vuelve a dar el micrófono a la escucha de «Zafiro».
        runCatching { WakeWord.startIfEnabled(this) }
        if (!isLocked()) {
            unlocked.value = true
            return
        }
        lockPanel()
        if (asking) return
        asking = true
        QuickAccess.requestUnlock(this) {
            asking = false
            unlocked.value = true
        }
    }

    override fun onStop() {
        super.onStop()
        // Pantalla apagada con el panel abierto.
        if (isLocked()) lockPanel()
    }

    private fun isLocked(): Boolean = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun lockPanel() {
        if (!unlocked.value) return
        unlocked.value = false
        (application as ZafiroApplication).container.voiceIfCreated()?.stopListening()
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
