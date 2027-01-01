package com.dremarc.zafiro.system

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.data.settings.BridgeTokenStore
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.voice.ConfirmationGate
import com.dremarc.zafiro.voice.ContactResolver
import com.dremarc.zafiro.voice.GateOutcome
import com.dremarc.zafiro.voice.PhoneActions
import com.dremarc.zafiro.voice.bridgeText
import com.dremarc.zafiro.voice.VoiceCommand
import kotlinx.coroutines.launch

/**
 * Punto de entrada invisible de los enlaces zafiro:// (el puente MCP de Claude Code en el portátil).
 * Comprueba que el puente esté activado y la clave, pasa la orden por [ConfirmationGate] (las llamadas
 * y los mensajes se confirman en el teléfono) y escribe el resultado en logcat con la etiqueta [LOG_TAG],
 * donde lo lee el servidor MCP.
 */
class BridgeActivity : ComponentActivity() {

    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = BridgeTokenStore.get(this)
        val link = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString.orEmpty()
        val request = BridgeRequest.parse(link, if (store.enabled) store.token() else "")
        when {
            request is BridgeRequest.Rejected && !store.enabled -> finishWith(request.requestId, false, tr("La conexión con Claude Code está desactivada en Ajustes"))
            request is BridgeRequest.Rejected -> finishWith(request.requestId, false, tr(request.reason))
            request is BridgeRequest.Action -> lifecycleScope.launch { run(request) }
        }
    }

    private suspend fun run(request: BridgeRequest.Action) {
        val command = when (val built = BridgeActions.toCommand(request.name, request.args)) {
            is BridgeCommand.Invalid -> return finishWith(request.requestId, false, built.reason)
            is BridgeCommand.Ready -> resolveContact(built.command)
        }
        val container = (application as ZafiroApplication).container
        val actions = PhoneActions(applicationContext, phone = { container.phoneControl }, reminders = container.reminders)
        val gate = ConfirmationGate()
        val outcome = when (val submitted = gate.submit(command)) {
            is GateOutcome.AskConfirmation -> {
                if (!ask(describe(submitted.command))) return finishWith(request.requestId, false, tr("Cancelado."))
                gate.confirm()
            }
            else -> submitted
        }
        if (outcome !is GateOutcome.Execute) return finishWith(request.requestId, false, tr("Cancelado."))
        val result = actions.execute(outcome)
        finishWith(request.requestId, result.ok, result.bridgeText())
    }

    private suspend fun resolveContact(command: VoiceCommand): VoiceCommand {
        val resolver = ContactResolver(applicationContext)
        return when {
            command is VoiceCommand.Call && command.number == null ->
                resolver.find(command.target)?.let { command.copy(number = it.number, displayName = it.name) } ?: command
            command is VoiceCommand.SendMessage && command.number == null ->
                resolver.find(command.contact)?.let { command.copy(number = it.number, displayName = it.name) } ?: command
            else -> command
        }
    }

    private fun describe(command: VoiceCommand): String = when (command) {
        is VoiceCommand.Call -> tr("Claude Code pide llamar a {0} ({1}).", command.displayName ?: command.target, command.number ?: "?")
        is VoiceCommand.SendMessage -> tr(
            "Claude Code pide enviar a {0} ({1}): {2}",
            command.displayName ?: command.contact,
            command.number ?: "?",
            command.text,
        )
        else -> tr("Claude Code pide una acción.")
    }

    /** Espera la respuesta del usuario en el teléfono; cerrar el aviso cuenta como no. */
    private suspend fun ask(prompt: String): Boolean = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        val builder = AlertDialog.Builder(this)
            .setTitle(tr("Confirmar"))
            .setMessage(prompt)
            .setCancelable(false)
            .setPositiveButton(tr("Sí, hazlo")) { _, _ -> if (cont.isActive) cont.resume(true) { } }
            .setNegativeButton(tr("Cancelar")) { _, _ -> if (cont.isActive) cont.resume(false) { } }
        dialog = builder.show()
        cont.invokeOnCancellation { dialog?.dismiss() }
    }

    private fun finishWith(id: String, ok: Boolean, text: String) {
        val clean = text.replace('\n', ' ').take(MAX_LOG)
        Log.i(LOG_TAG, "$id|${if (ok) "OK" else "ERROR"}|$clean")
        Toast.makeText(this, "Zafiro: $clean", if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onDestroy() {
        dialog?.dismiss()
        super.onDestroy()
    }

    companion object {
        const val LOG_TAG = "ZafiroBridge"
        private const val MAX_LOG = 500
    }
}
