package com.dremarc.zafiro

import android.app.Application
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.reminders.ReminderPlanner
import com.dremarc.zafiro.system.QuickAccess
import com.dremarc.zafiro.system.SystemPhoneControl
import com.dremarc.zafiro.voice.NoOpPhoneControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class ZafiroApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        runCatching { com.dremarc.zafiro.data.localai.LocalAi.shared(this) }
        // Nada de esto hace falta para pintar la primera pantalla: fuera del hilo principal.
        val shortcutLabel = tr("Hablar con Zafiro")
        bgScope.launch {
            runCatching { ReminderPlanner.schedule(this@ZafiroApplication) }
            runCatching {
                com.dremarc.zafiro.data.update.UpdateNoticeScheduler.apply(this@ZafiroApplication, com.dremarc.zafiro.data.update.UpdateNoticePrefs(this@ZafiroApplication).enabled)
            }
            runCatching { QuickAccess.publishShortcut(this@ZafiroApplication, shortcutLabel) }
        }
        // Si activaste «Despertar con Zafiro», vuelve a escuchar al abrirse la app.
        runCatching { com.dremarc.zafiro.wake.WakeWord.startIfEnabled(this) }
        val system = SystemPhoneControl(this)
        // El asistente usa el control real solo mientras el usuario mantiene concedido algún acceso.
        appScope.launch {
            SystemPhoneControl.anyConnected().distinctUntilChanged().collect { connected ->
                container.phoneControl = if (connected) system else NoOpPhoneControl
            }
        }
    }
}
