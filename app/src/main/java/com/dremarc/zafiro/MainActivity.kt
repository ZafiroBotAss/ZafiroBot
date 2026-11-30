package com.dremarc.zafiro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.ui.navigation.AppNavHost
import com.dremarc.zafiro.ui.theme.ZafiroTheme
import com.dremarc.zafiro.ui.update.UpdateDialog

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as ZafiroApplication).container

        if (savedInstanceState == null) container.updater.check(silent = true)

        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
            ZafiroTheme(darkTheme = settings.darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(container = container)
                    UpdateDialog(container.updater)
                }
            }
        }
    }
}
