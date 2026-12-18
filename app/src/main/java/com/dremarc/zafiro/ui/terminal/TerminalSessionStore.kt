package com.dremarc.zafiro.ui.terminal

import com.dremarc.zafiro.i18n.tr
import android.content.ClipData
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.data.linux.LinuxEnvironment
import com.dremarc.zafiro.data.linux.SetupState
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.dremarc.zafiro.data.linux.AiTool

/** Herramientas de IA: cuáles están, cuál se instala y el último error. */
data class ToolsState(
    val installed: Set<AiTool> = emptySet(),
    val installing: AiTool? = null,
    val tcodeInstalled: Boolean = false,
    val installingTcode: Boolean = false,
    val error: String? = null,
) {
    val busy: Boolean get() = installing != null || installingTcode
}

/**
 * Dueño de la sesión de terminal. Vive con el proceso de la app, no con la pantalla,
 * así la sesión sobrevive a salir y volver a Terminal.
 */
class TerminalSessionStore(
    private val appContext: Context,
    private val linux: LinuxEnvironment,
    /** Claves para el entorno de la sesión; vacío si el usuario no lo activó. */
    private val secrets: () -> Map<String, String> = { emptyMap() },
) {
    val setupState: StateFlow<SetupState> = linux.state

    private val _session = MutableStateFlow<TerminalSession?>(null)
    val session: StateFlow<TerminalSession?> = _session.asStateFlow()

    private val _finished = MutableStateFlow(false)

    /** true cuando el shell ha terminado (exit, fallo...). */
    val finished: StateFlow<Boolean> = _finished.asStateFlow()

    /** Ctrl de un solo uso, activado desde la barra de teclas extra. */
    val ctrlActive = MutableStateFlow(false)

    // La instalación no debe morir al salir de la pantalla: vive en el alcance de la app.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Vista visible ahora mismo; null cuando la pantalla no está en primer plano. */
    private var view: TerminalView? = null

    fun install() {
        scope.launch {
            startKeepAlive()
            try {
                linux.install()
            } finally {
                if (_session.value == null || _finished.value) stopKeepAlive()
            }
        }
    }

    private val _tools = MutableStateFlow(ToolsState())
    val tools: StateFlow<ToolsState> = _tools.asStateFlow()

    fun refreshTools() {
        _tools.value = _tools.value.copy(
            installed = AiTool.values().filter(linux::isInstalled).toSet(),
            tcodeInstalled = linux.isTcodeInstalled(),
        )
    }

    fun installTcode() {
        if (_tools.value.busy) return
        _tools.value = _tools.value.copy(installingTcode = true, error = null)
        scope.launch {
            try {
                val error = linux.installTcode()
                _tools.value = _tools.value.copy(error = error)
            } finally {
                _tools.value = _tools.value.copy(installingTcode = false)
                refreshTools()
            }
        }
    }

    /** Escribe `tcode` en la sesión viva. Si hay un programa en primer plano, el texto le llega a él. */
    fun openTcode() {
        ensureSession()
        ctrlActive.value = false
        "tcode\r".forEach(::sendChar)
    }

    fun installTool(tool: AiTool) {
        if (_tools.value.busy) return
        _tools.value = _tools.value.copy(installing = tool, error = null)
        scope.launch {
            startKeepAlive()
            try {
                val error = linux.installTool(tool)
                _tools.value = _tools.value.copy(error = error)
            } finally {
                _tools.value = _tools.value.copy(installing = null)
                refreshTools()
                if (_session.value == null || _finished.value) stopKeepAlive()
            }
        }
    }

    /** Crea la sesión si Linux está listo y no hay una viva. Es idempotente. */
    fun ensureSession() {
        if (_session.value != null && !_finished.value) return
        if (linux.state.value != SetupState.Ready) return
        val spec = linux.launchSpec(secrets())
        _finished.value = false
        _session.value = TerminalSession(
            spec.executable,
            spec.cwd,
            spec.args.toTypedArray(),
            spec.env.toTypedArray(),
            TRANSCRIPT_ROWS,
            sessionClient,
        )
        startKeepAlive()
    }

    /** Descarta la sesión actual (si sigue viva) y arranca otra. */
    fun restart() {
        _session.value?.finishIfRunning()
        copiedLink = null
        _session.value = null
        ensureSession()
    }

    fun attach(terminalView: TerminalView) {
        view = terminalView
    }

    fun detach(terminalView: TerminalView) {
        if (view === terminalView) view = null
    }

    /** Último enlace que un programa copió al portapapeles (por ejemplo, con "c" en Claude Code). */
    private var copiedLink: String? = null

    fun paste() {
        val session = _session.value ?: return
        val clip = appContext.getSystemService(ClipboardManager::class.java)?.primaryClip
        if (clip == null || clip.itemCount == 0) {
            toast(tr("El portapapeles está vacío"))
            return
        }
        session.emulator?.paste(clip.getItemAt(0).coerceToText(appContext).toString())
    }

    fun openLink() {
        val transcript = _session.value?.emulator?.screen?.transcriptTextWithFullLinesJoined.orEmpty()
        val url = pickLink(copiedLink, transcript)
        when {
            url == null -> toast(tr("No hay enlaces en la terminal"))
            isCutLoginLink(url) -> toast(tr("El enlace se ve cortado: pulsa c y vuelve a tocar Abrir enlace"))
            else -> try {
                appContext.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: ActivityNotFoundException) {
                toast(tr("No hay navegador para abrir el enlace"))
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
    }

    fun toggleCtrl() {
        ctrlActive.value = !ctrlActive.value
    }

    /** ESC, TAB o flechas. Usa la vista para respetar el modo de cursor del emulador. */
    fun sendKey(keyCode: Int) {
        val mods = if (ctrlActive.value) KeyHandler.KEYMOD_CTRL else 0
        ctrlActive.value = false
        liveView()?.handleKeyCode(keyCode, mods)
    }

    /** Carácter de la barra (/ o -). Aplica Ctrl si está activo. */
    fun sendChar(char: Char) {
        liveView()?.inputCodePoint(char.code, false, false)
    }

    // handleKeyCode() y inputCodePoint() necesitan sesión y emulador ya creados.
    private fun liveView(): TerminalView? = view?.takeIf { it.currentSession?.emulator != null }

    private fun startKeepAlive() {
        ContextCompat.startForegroundService(appContext, Intent(appContext, TerminalKeepAliveService::class.java))
    }

    // La parada va como orden al servicio: así startForeground() siempre ocurre antes.
    private fun stopKeepAlive() {
        val stop = Intent(appContext, TerminalKeepAliveService::class.java)
            .setAction(TerminalKeepAliveService.ACTION_STOP)
        ContextCompat.startForegroundService(appContext, stop)
    }

    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            view?.onScreenUpdated()
        }

        override fun onTitleChanged(changedSession: TerminalSession) = Unit

        override fun onSessionFinished(finishedSession: TerminalSession) {
            // Ignora el aviso de una sesión ya sustituida por restart().
            if (finishedSession !== _session.value) return
            _finished.value = true
            stopKeepAlive()
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            asLink(text)?.let { copiedLink = it }
            appContext.getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText("terminal", text))
        }

        override fun onPasteTextFromClipboard(session: TerminalSession) {
            val clip = appContext.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return
            // paste() filtra caracteres de control y respeta bracketed paste.
            session.emulator?.paste(clip.getItemAt(0).coerceToText(appContext).toString())
        }

        override fun onBell(session: TerminalSession) = Unit

        override fun onColorsChanged(session: TerminalSession) {
            view?.onScreenUpdated()
        }

        override fun onTerminalCursorStateChange(state: Boolean) = Unit

        override fun getTerminalCursorStyle(): Int? = null

        override fun logError(tag: String, message: String) {
            Log.e(tag, message)
        }

        override fun logWarn(tag: String, message: String) {
            Log.w(tag, message)
        }

        override fun logInfo(tag: String, message: String) {
            Log.i(tag, message)
        }

        override fun logDebug(tag: String, message: String) {
            Log.d(tag, message)
        }

        override fun logVerbose(tag: String, message: String) {
            Log.v(tag, message)
        }

        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
            Log.e(tag, message, e)
        }

        override fun logStackTrace(tag: String, e: Exception) {
            Log.e(tag, "", e)
        }
    }

    private companion object {
        const val TRANSCRIPT_ROWS = 2000
    }
}
