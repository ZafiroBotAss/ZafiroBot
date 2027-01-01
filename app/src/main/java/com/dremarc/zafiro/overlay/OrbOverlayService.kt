package com.dremarc.zafiro.overlay

import androidx.compose.foundation.layout.PaddingValues
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.common.paperSheet
import com.dremarc.zafiro.ui.common.TornPaperShape
import com.dremarc.zafiro.ui.common.Button
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.AssistantEntry
import com.dremarc.zafiro.ui.anim.AssistantOrb
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.ui.theme.ZafiroTheme
import com.dremarc.zafiro.voice.VoiceController
import com.dremarc.zafiro.voice.VoiceStatus
import com.dremarc.zafiro.wake.OrbCaption
import com.dremarc.zafiro.wake.OrbSession
import com.dremarc.zafiro.wake.OrbStep
import com.dremarc.zafiro.wake.WakePause
import com.dremarc.zafiro.wake.WakeWord
import com.dremarc.zafiro.wake.WakeWordService

class OrbOverlayService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val owner = OrbLifecycleOwner()
    private var view: ComposeView? = null
    private var controller: VoiceController? = null
    private var since = 0L
    private var heard = false
    private var started = false
    private var keepGoing = false
    private var closing = false

    private val tick = object : Runnable {
        override fun run() {
            if (view == null || closing) return
            step()
            if (view != null && !closing) main.postDelayed(this, TICK_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (view != null) return START_NOT_STICKY
        val voice = (application as? ZafiroApplication)?.container?.voice
        val locked = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        if (voice == null || locked || !OrbPrefs(this).canDraw() || !show(voice)) {
            fallbackToPanel()
            stopSelf()
            return START_NOT_STICKY
        }
        controller = voice
        WakeWordService.panelAlive = true
        WakeWord.pause(WakePause.PANEL)
        since = SystemClock.elapsedRealtime()
        keepGoing = WakeWord.keepConversation(this)
        voice.startListening()
        main.postDelayed(tick, TICK_MS)
        Log.d(TAG, "orbe visible")
        return START_NOT_STICKY
    }

    private fun show(voice: VoiceController): Boolean = runCatching {
        owner.create()
        val manager = getSystemService(WindowManager::class.java)
        val container = (application as ZafiroApplication).container
        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
                ZafiroTheme(darkTheme = settings.darkTheme, tintSystemBars = false) {
                    OrbCard(voice, onClose = ::dismissByUser)
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (resources.displayMetrics.density * TOP_OFFSET_DP).toInt()
        }
        manager.addView(composeView, params)
        view = composeView
        owner.start()
        true
    }.getOrElse {
        Log.d(TAG, "orbe no disponible: ${it.javaClass.simpleName}")
        false
    }

    private fun step() {
        val voice = controller ?: return
        val ui = voice.state.value
        if (ui.transcript.isNotBlank() || ui.status == VoiceStatus.Thinking || ui.status == VoiceStatus.Speaking) heard = true
        if (ui.status != VoiceStatus.Idle) started = true
        when (
            OrbSession.step(
                status = ui.status,
                transcript = ui.transcript,
                hasError = ui.error != null,
                pending = ui.pending != null,
                quietForMs = SystemClock.elapsedRealtime() - since,
                started = started,
                keepGoing = keepGoing,
            )
        ) {
            OrbStep.WAIT -> if (started && (ui.status != VoiceStatus.Listening || ui.transcript.isNotBlank())) since = SystemClock.elapsedRealtime()
            OrbStep.LISTEN_AGAIN -> {
                since = SystemClock.elapsedRealtime()
                voice.startListening()
            }
            OrbStep.CLOSE -> finishSession(if (ui.error != null) ERROR_LINGER_MS else 0L)
            OrbStep.HAND_OVER -> handOver()
        }
    }

    private fun handOver() {
        closing = true
        val opened = runCatching {
            startActivity(AssistantEntry.openVoiceIntent(this, handsFree = true).putExtra(AssistantEntry.EXTRA_RESUME, true))
        }.isSuccess
        if (!opened) {
            Log.d(TAG, "no se pudo abrir el panel; se cancela la confirmación")
            controller?.cancel()
            end()
            return
        }
        Log.d(TAG, "confirmación en el panel")
        WakeWordService.panelAlive = false
        removeView()
        main.postDelayed({ if (!WakeWordService.panelAlive) WakeWord.resume(WakePause.PANEL) }, HANDOVER_GRACE_MS)
        stopSelf()
    }

    private fun dismissByUser() {
        controller?.stopListening()
        finishSession(0L)
    }

    private fun finishSession(lingerMs: Long) {
        if (closing) return
        closing = true
        main.removeCallbacks(tick)
        main.postDelayed({ end() }, lingerMs)
    }

    private fun end() {
        controller?.closeSession()
        WakeWord.sessionEnded(heard)
        WakeWordService.panelAlive = false
        WakeWord.resume(WakePause.PANEL)
        removeView()
        Log.d(TAG, "orbe cerrado")
        stopSelf()
    }

    private fun fallbackToPanel() {
        runCatching { startActivity(AssistantEntry.openVoiceIntent(this, handsFree = true)) }
            .onFailure { WakeWord.resume(WakePause.PANEL) }
    }

    private fun removeView() {
        main.removeCallbacksAndMessages(null)
        val current = view ?: return
        view = null
        runCatching { getSystemService(WindowManager::class.java).removeView(current) }
        owner.destroy()
    }

    override fun onDestroy() {
        if (view != null) {
            controller?.closeSession()
            WakeWordService.panelAlive = false
            WakeWord.resume(WakePause.PANEL)
            removeView()
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ZafiroWake"
        private const val TICK_MS = 250L
        private const val TOP_OFFSET_DP = 40
        private const val ERROR_LINGER_MS = 2_500L
        private const val HANDOVER_GRACE_MS = 6_000L

        fun start(context: Context): Boolean = runCatching {
            context.startService(Intent(context, OrbOverlayService::class.java)) != null
        }.getOrDefault(false)
    }
}

@Composable
private fun OrbCard(controller: VoiceController, onClose: () -> Unit) {
    val ui = controller.state.collectAsStateWithLifecycle()
    val status by remember { derivedStateOf { ui.value.status } }
    val caption by remember {
        derivedStateOf { OrbCaption.of(ui.value.status, ui.value.transcript, ui.value.reply, ui.value.error) }
    }
    val label = when (status) {
        VoiceStatus.Listening -> tr("Escuchando…")
        VoiceStatus.Thinking -> tr("Pensando…")
        VoiceStatus.Speaking -> tr("Hablando…")
        VoiceStatus.Error -> tr("Error")
        VoiceStatus.Idle -> tr("Listo")
    }
    Surface(
        // El mismo papel arrancado del panel, en chico.
        shape = remember { TornPaperShape(seed = 5) },
        color = Arena.background,
        contentColor = Arena.textPrimary,
        shadowElevation = 8.dp,
        modifier = Modifier.padding(horizontal = Spacing.md).widthIn(max = 340.dp),
    ) {
        Row(
            Modifier.paperSheet().padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.md, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            AssistantOrb(status = status, amplitude = { ui.value.amplitude }, modifier = Modifier.size(60.dp))
            Column(Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (caption.isNotBlank()) {
                    Text(
                        caption,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Button(onClick = onClose, contentPadding = PaddingValues(horizontal = Spacing.md)) { Text(tr("Callar")) }
        }
    }
}
