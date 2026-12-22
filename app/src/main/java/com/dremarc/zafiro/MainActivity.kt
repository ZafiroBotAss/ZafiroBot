package com.dremarc.zafiro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.update.UpdateNotice
import com.dremarc.zafiro.system.AssistantEntry
import com.dremarc.zafiro.ui.navigation.AppNavHost
import com.dremarc.zafiro.ui.theme.ZafiroTheme
import com.dremarc.zafiro.ui.update.UpdateDialog
import com.dremarc.zafiro.wake.WakeWord

class MainActivity : ComponentActivity() {

    /** Contador de peticiones de voz: cada incremento navega a la pantalla del asistente. */
    private val voiceRequest = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as ZafiroApplication).container

        if (savedInstanceState == null) {
            container.updater.check(silent = true)
            handleVoiceIntent(intent)
        }

        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
            val request by voiceRequest
            ZafiroTheme(darkTheme = settings.darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(container = container, voiceRequest = request)
                    UpdateDialog(container.updater)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Tras encender el teléfono, Android solo da el micrófono a la escucha si se abre la app.
        runCatching { WakeWord.startIfEnabled(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleVoiceIntent(intent)
        if (intent.getBooleanExtra(UpdateNotice.EXTRA_OPEN_UPDATE, false)) {
            (application as ZafiroApplication).container.updater.check(silent = true)
        }
    }

    private fun handleVoiceIntent(intent: Intent?) {
        if (AssistantEntry.isVoiceRequest(intent)) voiceRequest.intValue++
    }
}
