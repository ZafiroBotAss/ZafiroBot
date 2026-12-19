package com.dremarc.zafiro.system

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

enum class SendStatus { SENT, READY_TO_SEND, FAILED, UNAVAILABLE }

/** [step] indica hasta dónde llegó el flujo; nunca contiene texto de la pantalla. */
data class SendResult(val status: SendStatus, val step: String)

/**
 * Puente seguro entre la app y [ZafiroAccessibilityService]. Todas las operaciones fallan con
 * false/vacío si el servicio no está activo. Nada de lo leído se registra ni se guarda.
 */
object SystemBridge {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    private var service: ZafiroAccessibilityService? = null

    internal fun attach(s: ZafiroAccessibilityService) {
        service = s
        _isConnected.value = true
    }

    internal fun detach(s: ZafiroAccessibilityService) {
        if (service === s) {
            service = null
            _isConnected.value = false
        }
    }

    fun activePackage(): String? = service?.rootInActiveWindow?.let { root ->
        try { root.packageName?.toString() } finally { recycle(root) }
    }

    fun readScreen(): String {
        val root = service?.rootInActiveWindow ?: return ""
        return try {
            ScreenText.flatten(NodeAdapter(root, owned = false))
        } finally {
            recycle(root)
        }
    }

    /** Pulsa el elemento cuyo texto o descripción coincide; sube hasta un padre pulsable si hace falta. */
    fun clickByText(text: String, exact: Boolean = false): Boolean {
        if (text.isBlank()) return false
        val root = service?.rootInActiveWindow ?: return false
        try {
            val candidates = root.findAccessibilityNodeInfosByText(text.trim()).orEmpty()
                .filter { !exact || (!it.isEditable && matchRank(it, text) >= 2) }
            val ordered = candidates.sortedByDescending { matchRank(it, text) }
            for (node in ordered) {
                if (clickOrClimb(node)) return true
            }
            return false
        } finally {
            recycle(root)
        }
    }

    /** Escribe [text] en el campo con foco de entrada o, si no hay, en el primer campo editable. */
    fun typeText(text: String): Boolean {
        val s = service ?: return false
        val root = s.rootInActiveWindow ?: return false
        try {
            val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
                ?: findFirst(root) { it.isEditable && it.isVisibleToUser }
                ?: return false
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } finally {
            recycle(root)
        }
    }

    fun scroll(forward: Boolean = true): Boolean {
        val root = service?.rootInActiveWindow ?: return false
        try {
            val node = findFirst(root) { it.isScrollable && it.isVisibleToUser } ?: return false
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            return node.performAction(action)
        } finally {
            recycle(root)
        }
    }

    fun back(): Boolean = global(AccessibilityService.GLOBAL_ACTION_BACK)
    fun home(): Boolean = global(AccessibilityService.GLOBAL_ACTION_HOME)
    fun recents(): Boolean = global(AccessibilityService.GLOBAL_ACTION_RECENTS)
    fun notifications(): Boolean = global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)

    private fun global(action: Int): Boolean = service?.performGlobalAction(action) ?: false

    /**
     * Primitiva para mensajería: abre la app, busca [contact], lo abre y escribe [message].
     * Solo pulsa Enviar si [confirmedSend] es true (confirmación explícita del usuario);
     * si no, deja el mensaje escrito y devuelve READY_TO_SEND.
     */
    suspend fun sendMessageViaApp(
        context: Context,
        packageName: String,
        contact: String,
        message: String,
        confirmedSend: Boolean,
        stepTimeoutMs: Long = 6000,
    ): SendResult {
        if (service == null) return SendResult(SendStatus.UNAVAILABLE, "servicio")
        val launch = InstalledApps(context).launchIntent(packageName)
            ?: return SendResult(SendStatus.FAILED, "app no instalada")
        context.startActivity(launch)
        if (!waitFor(stepTimeoutMs) { activePackage() == packageName }) return SendResult(SendStatus.FAILED, "abrir app")

        if (!stepClick(stepTimeoutMs, SEARCH_LABELS)) return SendResult(SendStatus.FAILED, "buscar")
        delay(400)
        if (!waitFor(stepTimeoutMs) { typeText(contact) }) return SendResult(SendStatus.FAILED, "escribir contacto")
        if (!stepClick(stepTimeoutMs, listOf(contact))) return SendResult(SendStatus.FAILED, "abrir contacto")
        delay(600)
        if (!waitFor(stepTimeoutMs) { typeText(message) }) return SendResult(SendStatus.FAILED, "escribir mensaje")

        if (!confirmedSend) return SendResult(SendStatus.READY_TO_SEND, "mensaje escrito")
        if (activePackage() != packageName) return SendResult(SendStatus.FAILED, "app cambiada")
        if (!stepClick(stepTimeoutMs, SEND_LABELS, exact = true)) return SendResult(SendStatus.FAILED, "enviar")
        return SendResult(SendStatus.SENT, "enviado")
    }

    private suspend fun stepClick(timeoutMs: Long, labels: List<String>, exact: Boolean = false): Boolean =
        waitFor(timeoutMs) { labels.any { clickByText(it, exact) } }

    private suspend fun waitFor(timeoutMs: Long, check: () -> Boolean): Boolean =
        withTimeoutOrNull(timeoutMs) {
            while (!check()) delay(250)
            true
        } ?: false

    private val SEARCH_LABELS = listOf("Search", "Buscar", "Pesquisar", "Rechercher")
    private val SEND_LABELS = listOf("Send", "Enviar", "Envoyer")

    private fun matchRank(node: AccessibilityNodeInfo, query: String): Int {
        val q = query.trim()
        val exact = node.text?.toString().equals(q, ignoreCase = true) ||
            node.contentDescription?.toString().equals(q, ignoreCase = true)
        return (if (exact) 2 else 0) + (if (node.isVisibleToUser) 1 else 0)
    }

    private fun clickOrClimb(start: AccessibilityNodeInfo): Boolean {
        var node: AccessibilityNodeInfo? = start
        var depth = 0
        while (node != null && depth < 6) {
            if (node.isClickable && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            node = node.parent
            depth++
        }
        return false
    }

    private fun findFirst(root: AccessibilityNodeInfo, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 2000) {
            val node = queue.removeFirst()
            visited++
            if (predicate(node)) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        if (android.os.Build.VERSION.SDK_INT < 33) node.recycle()
    }

    private class NodeAdapter(private val node: AccessibilityNodeInfo, private val owned: Boolean) : ScreenTextNode {
        override val text get() = node.text
        override val contentDescription get() = node.contentDescription
        override val isVisible get() = node.isVisibleToUser
        override val isSensitive get() = node.isPassword
        override val childCount get() = node.childCount
        override fun child(index: Int): ScreenTextNode? = node.getChild(index)?.let { NodeAdapter(it, owned = true) }
        override fun release() {
            if (owned) recycle(node)
        }
    }
}
