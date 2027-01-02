package com.dremarc.zafiro.system

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import com.dremarc.zafiro.voice.NodeLabel
import com.dremarc.zafiro.voice.StepTarget
import com.dremarc.zafiro.voice.TapMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

enum class ScreenActionResult { DONE, FAILED, BLOCKED, UNAVAILABLE }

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
            windowPackage = null
            windowClass = null
            windowTitle = null
            foregroundPackage = null
            sensitiveForeground = false
        }
    }

    // --- Modo de apps sensibles -------------------------------------------------------------------
    // Mientras la app del primer plano esté en la lista de SensitiveAppsStore, NADA de este puente lee
    // la pantalla ni actúa sobre ella. Todo punto de entrada pasa por safeRoot() / blockedNow():
    // decide por el paquete del primer plano AHORA (último evento de ventana y, al leer, el paquete de
    // la raíz), no solo por el indicador, que puede quedar viejo si cambia la lista.

    /** Indicador de «estoy en una app sensible»; lo pone el servicio al ver la ventana, solo con el nombre del paquete. */
    @Volatile private var sensitiveForeground = false

    /** Solo el nombre del paquete de la última ventana (nunca clase ni título si es sensible). */
    @Volatile private var foregroundPackage: String? = null

    /** Entra una app sensible: se borra lo guardado de la ventana y no se lee ni su clase ni su título. */
    internal fun enterSensitive(packageName: String?) {
        sensitiveForeground = true
        foregroundPackage = packageName
        windowPackage = null
        windowClass = null
        windowTitle = null
    }

    /** Sale de una app sensible: se reanuda el comportamiento normal. */
    internal fun leaveSensitive() {
        sensitiveForeground = false
    }

    /** Al conectar el servicio: solo el nombre del paquete de la ventana activa, para empezar bloqueado si hace falta. */
    internal fun syncForegroundOnConnect() {
        val s = service ?: return
        val root = runCatching { s.rootInActiveWindow }.getOrNull() ?: return
        val pkg = try { root.packageName?.toString() } finally { recycle(root) }
        if (SensitiveAppsStore.get(s).shouldBlock(pkg)) enterSensitive(pkg) else seedForeground(pkg)
    }

    /** Guarda el paquete del primer plano si aún no se sabía; solo el paquete conocido por el último evento, sin tocar la pantalla. */
    internal fun seedForeground(packageName: String?) {
        if (foregroundPackage == null) foregroundPackage = packageName
    }

    /** ¿Hay que negarse a leer o tocar la pantalla ahora? Sin servicio no aplica (las demás comprobaciones fallan). */
    fun isSensitiveForeground(): Boolean {
        val s = service ?: return false
        return SensitiveAppsStore.get(s).shouldBlock(foregroundPackage, sensitiveForeground)
    }

    /** Lo mismo, mirando además el paquete de la ventana activa (solo su nombre) por si un evento aún no llegó. */
    private fun blockedNow(): Boolean {
        if (isSensitiveForeground()) return true
        safeRoot()?.let { recycle(it) }
        return isSensitiveForeground()
    }

    /**
     * ÚNICO acceso a la raíz de la ventana activa. null si hay una app sensible delante: no se toca nada
     * más de ella. Se lee solo el nombre del paquete de la raíz para comprobarlo en vivo.
     */
    private fun safeRoot(): AccessibilityNodeInfo? {
        val s = service ?: return null
        if (isSensitiveForeground()) return null
        val root = s.rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString()
        if (SensitiveAppsStore.get(s).shouldBlock(pkg)) {
            recycle(root)
            enterSensitive(pkg)
            return null
        }
        return root
    }

    @Volatile private var windowPackage: String? = null
    @Volatile private var windowClass: String? = null
    @Volatile private var windowTitle: String? = null

    internal fun onWindowChanged(packageName: String?, className: String?, title: String?) {
        foregroundPackage = packageName
        windowPackage = packageName
        windowClass = className
        windowTitle = title?.take(120)
    }

    fun currentPackage(): String? = activePackage()

    /** Servicio activo, para la tarjeta flotante del control de apps; null si la accesibilidad está apagada. */
    internal fun overlayService(): AccessibilityService? = service

    fun isScreenActionAllowed(packageName: String? = currentPackage()): Boolean {
        val s = service ?: return false
        if (blockedNow() || SensitiveAppsStore.get(s).isSensitive(packageName)) return false
        val sameWindow = packageName != null && packageName == windowPackage
        // Ajustes sin saber qué pantalla es: se trata como protegida.
        if (ScreenActionPolicy.isUnknownSettingsScreen(
                packageName,
                if (sameWindow) windowClass else null,
                if (sameWindow) windowTitle else null,
            )
        ) return false
        return ScreenActionPolicy.isScreenActionAllowed(
            packageName,
            windowClass = if (sameWindow) windowClass else null,
            windowTitle = if (sameWindow) windowTitle else null,
            ownPackage = s.packageName,
        )
    }

    val canTakeScreenshot: Boolean get() = service != null && ScreenCapture.canTakeScreenshot(Build.VERSION.SDK_INT)

    fun screenSize(): Pair<Int, Int>? {
        val s = service ?: return null
        val wm = s.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return null
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val p = android.graphics.Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(p)
            p.x to p.y
        }.takeIf { it.first > 0 && it.second > 0 }
    }

    suspend fun tapAt(relX: Int, relY: Int): ScreenActionResult = pressAt(relX, relY, TAP_MS)

    suspend fun longPress(relX: Int, relY: Int, durationMs: Long = LONG_PRESS_MS): ScreenActionResult =
        pressAt(relX, relY, ScreenGeometry.clampDuration(durationMs, 400, 10_000))

    suspend fun doubleTap(relX: Int, relY: Int): ScreenActionResult {
        val first = pressAt(relX, relY, TAP_MS)
        if (first != ScreenActionResult.DONE) return first
        delay(DOUBLE_TAP_GAP_MS)
        return pressAt(relX, relY, TAP_MS)
    }

    suspend fun swipe(relX1: Int, relY1: Int, relX2: Int, relY2: Int, durationMs: Long = SWIPE_MS): ScreenActionResult {
        if (blockedNow()) return ScreenActionResult.BLOCKED
        if (!ScreenGeometry.isValidRelative(relX1, relY1) || !ScreenGeometry.isValidRelative(relX2, relY2)) return ScreenActionResult.FAILED
        val (w, h) = screenSize() ?: return ScreenActionResult.UNAVAILABLE
        val a = ScreenGeometry.toAbsolute(relX1, relY1, w, h)
        val b = ScreenGeometry.toAbsolute(relX2, relY2, w, h)
        val path = Path().apply {
            moveTo(a.x.toFloat(), a.y.toFloat())
            lineTo(b.x.toFloat(), b.y.toFloat())
        }
        return gesture(path, ScreenGeometry.clampDuration(durationMs, 100, 5_000))
    }

    private suspend fun pressAt(relX: Int, relY: Int, durationMs: Long): ScreenActionResult {
        if (blockedNow()) return ScreenActionResult.BLOCKED
        if (!ScreenGeometry.isValidRelative(relX, relY)) return ScreenActionResult.FAILED
        val (w, h) = screenSize() ?: return ScreenActionResult.UNAVAILABLE
        val p = ScreenGeometry.toAbsolute(relX, relY, w, h)
        val path = Path().apply { moveTo(p.x.toFloat(), p.y.toFloat()) }
        return gesture(path, durationMs)
    }

    private suspend fun gesture(path: Path, durationMs: Long): ScreenActionResult {
        val s = service ?: return ScreenActionResult.UNAVAILABLE
        if (blockedNow() || !isScreenActionAllowed()) return ScreenActionResult.BLOCKED
        val description = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        val completed = withContext(Dispatchers.Main) {
            withTimeoutOrNull(durationMs + GESTURE_TIMEOUT_MARGIN_MS) {
                suspendCancellableCoroutine { cont ->
                    val callback = object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                    val accepted = try {
                        // Última comprobación justo antes de tocar, ya en el hilo principal.
                        !isSensitiveForeground() && s.dispatchGesture(description, callback, null)
                    } catch (_: RuntimeException) {
                        false
                    }
                    if (!accepted && cont.isActive) cont.resume(false)
                }
            }
        }
        return if (completed == true) ScreenActionResult.DONE else ScreenActionResult.FAILED
    }

    suspend fun screenshot(): Bitmap? {
        val s = service ?: return null
        if (Build.VERSION.SDK_INT < ScreenCapture.MIN_SCREENSHOT_API) return null
        if (blockedNow()) return null
        val raw = withTimeoutOrNull(SCREENSHOT_TIMEOUT_MS) { ScreenshotTaker.take(s) } ?: return null
        return try {
            ScreenshotTaker.scale(raw, ScreenCapture.MAX_WIDTH)
        } catch (_: RuntimeException) {
            null
        }
    }

    suspend fun screenshotJpeg(quality: Int = 70): ScreenshotResult {
        if (service == null) return ScreenshotResult.Unavailable(ScreenshotFailure.NO_SERVICE)
        if (!ScreenCapture.canTakeScreenshot(Build.VERSION.SDK_INT)) return ScreenshotResult.Unavailable(ScreenshotFailure.API_TOO_OLD)
        if (blockedNow() || !isScreenActionAllowed()) return ScreenshotResult.Unavailable(ScreenshotFailure.BLOCKED_APP)
        val bitmap = screenshot() ?: return ScreenshotResult.Unavailable(ScreenshotFailure.FAILED)
        // Si justo entró una app sensible mientras se capturaba, se tira la imagen sin mirarla.
        if (isSensitiveForeground()) {
            bitmap.recycle()
            return ScreenshotResult.Unavailable(ScreenshotFailure.BLOCKED_APP)
        }
        return withContext(Dispatchers.Default) {
            try {
                if (ScreenCapture.isLikelySecureBlank(samplePixels(bitmap))) {
                    ScreenshotResult.Unavailable(ScreenshotFailure.SECURE_OR_BLANK)
                } else {
                    val out = ByteArrayOutputStream()
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(30, 95), out)) {
                        ScreenshotResult.Unavailable(ScreenshotFailure.FAILED)
                    } else {
                        ScreenshotResult.Captured(out.toByteArray(), bitmap.width, bitmap.height)
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun samplePixels(bitmap: Bitmap): IntArray =
        ScreenCapture.samplePoints(bitmap.width, bitmap.height).map { (x, y) -> bitmap.getPixel(x, y) }.toIntArray()

    fun nodesWithBounds(
        maxElements: Int = ScreenElements.MAX_ELEMENTS,
        maxLabel: Int = ScreenElements.MAX_LABEL,
    ): List<ScreenElement> {
        if (service == null || !isScreenActionAllowed()) return emptyList()
        val (w, h) = screenSize() ?: return emptyList()
        val root = safeRoot() ?: return emptyList()
        return try {
            ScreenElements.collect(NodeAdapter(root, owned = false), w, h, maxElements, maxLabel)
        } finally {
            recycle(root)
        }
    }

    private const val TAP_MS = 60L
    private const val LONG_PRESS_MS = 1000L
    private const val DOUBLE_TAP_GAP_MS = 90L
    private const val SWIPE_MS = 400L
    private const val GESTURE_TIMEOUT_MARGIN_MS = 3000L
    private const val SCREENSHOT_TIMEOUT_MS = 5000L

    /** Paquete de la ventana activa; null si no se sabe o si es una app sensible (no se revela cuál). */
    fun activePackage(): String? = safeRoot()?.let { root ->
        try { root.packageName?.toString() } finally { recycle(root) }
    }

    fun readScreen(): String {
        val root = safeRoot() ?: return ""
        return try {
            ScreenText.flatten(NodeAdapter(root, owned = false))
        } finally {
            recycle(root)
        }
    }

    /** Pulsa el elemento cuyo texto o descripción coincide; sube hasta un padre pulsable si hace falta. */
    fun clickByText(text: String, exact: Boolean = false): Boolean {
        if (text.isBlank()) return false
        val root = safeRoot() ?: return false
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
    fun typeText(text: String, submit: Boolean = false, only: String? = null): Boolean {
        if (service == null) return false
        val root = safeRoot() ?: return false
        try {
            val target = inputNode(root) ?: return false
            // Nunca en contraseñas, y en el control de apps solo en el campo que se confirmó.
            if (target.isPassword || (only != null && nodeKey(target, fieldName(target)) != only)) return false
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            if (!target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false
            if (!submit) return true
            return if (android.os.Build.VERSION.SDK_INT >= 30) {
                target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            } else {
                SEARCH_LABELS.any { clickByText(it, exact = true) }
            }
        } finally {
            recycle(root)
        }
    }

    /** El botón que se pediría confirmar; null si no hay uno claro. */
    fun findTapTarget(target: String): StepTarget? {
        val root = safeRoot() ?: return null
        return try {
            TapMatcher.choose(target, tapNodes(root).map { it.first })
        } finally {
            recycle(root)
        }
    }

    /** Pulsa solo el nodo confirmado: mismo nombre, mismo identificador y mismo sitio. */
    fun clickTarget(target: StepTarget): Boolean {
        val root = safeRoot() ?: return false
        try {
            val node = tapNodes(root).firstOrNull { it.first.key == target.key }?.second ?: return false
            return clickOrClimb(node)
        } finally {
            recycle(root)
        }
    }

    /** El campo donde se escribiría, con su nombre visible (nunca lo que ya tiene escrito). */
    fun findInputTarget(): StepTarget? {
        val root = safeRoot() ?: return null
        return try {
            inputNode(root)?.let {
                val name = fieldName(it)
                StepTarget(name, nodeKey(it, name), password = it.isPassword)
            }
        } finally {
            recycle(root)
        }
    }

    fun hasPasswordField(): Boolean {
        val root = safeRoot() ?: return false
        return try {
            findFirst(root) { it.isPassword && it.isVisibleToUser } != null
        } finally {
            recycle(root)
        }
    }

    private fun inputNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: findFirst(root) { it.isEditable && it.isVisibleToUser }

    private fun fieldName(node: AccessibilityNodeInfo): String =
        listOf(node.hintText, node.contentDescription, node.labeledBy?.text)
            .firstOrNull { !it.isNullOrBlank() }?.toString()?.trim().orEmpty()

    private fun nodeKey(node: AccessibilityNodeInfo, label: String): String {
        val bounds = Rect().also(node::getBoundsInScreen)
        return "${node.viewIdResourceName}|${bounds.flattenToString()}|$label"
    }

    private fun tapNodes(root: AccessibilityNodeInfo): List<Pair<NodeLabel, AccessibilityNodeInfo>> {
        val found = mutableListOf<Pair<NodeLabel, AccessibilityNodeInfo>>()
        findFirst(root) { node ->
            // En un campo editable el texto es lo escrito: se nombra por su pista.
            val text = (if (node.isEditable) node.hintText else node.text)?.toString().orEmpty()
            val description = node.contentDescription?.toString().orEmpty()
            if (node.isVisibleToUser && (text.isNotBlank() || description.isNotBlank())) {
                clickableFor(node)?.let { clickable ->
                    val other = if (clickable == node || clickable.isEditable) "" else
                        listOfNotNull(clickable.text, clickable.contentDescription).joinToString(" ")
                    val key = nodeKey(node, TapMatcher.label(text, description))
                    found += NodeLabel(text, description, key, other) to node
                }
            }
            false
        }
        return found
    }

    private fun clickableFor(start: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var node: AccessibilityNodeInfo? = start
        var depth = 0
        while (node != null && depth < 6) {
            if (node.isClickable && node.isEnabled) return node
            node = node.parent
            depth++
        }
        return null
    }

    fun scroll(forward: Boolean = true): Boolean {
        val root = safeRoot() ?: return false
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

    /** Atrás, inicio, recientes y notificaciones actúan sobre la pantalla: tampoco con una app sensible delante. */
    private fun global(action: Int): Boolean {
        val s = service ?: return false
        if (blockedNow()) return false
        return s.performGlobalAction(action)
    }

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
        if (SensitiveAppsStore.get(context).isSensitive(packageName) || blockedNow()) return SendResult(SendStatus.FAILED, "app sensible")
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

        // En WhatsApp nunca se pulsa Enviar, aunque llegue confirmedSend: lo envía el usuario.
        if (!confirmedSend || !WhatsAppSendPolicy.mayPressSend(packageName)) {
            return SendResult(SendStatus.READY_TO_SEND, "mensaje escrito")
        }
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

    private class NodeAdapter(private val node: AccessibilityNodeInfo, private val owned: Boolean) : ScreenElementNode {
        override val text get() = node.text
        override val contentDescription get() = node.contentDescription
        override val isVisible get() = node.isVisibleToUser
        override val isSensitive get() = node.isPassword
        override val childCount get() = node.childCount
        override val className: CharSequence? get() = node.className
        override val isClickable get() = node.isClickable && node.isEnabled
        override val isEditable get() = node.isEditable
        override val isScrollable get() = node.isScrollable
        override val boundsInScreen: ScreenRect
            get() {
                val r = Rect()
                node.getBoundsInScreen(r)
                return ScreenRect(r.left, r.top, r.right, r.bottom)
            }
        override fun child(index: Int): ScreenElementNode? = node.getChild(index)?.let { NodeAdapter(it, owned = true) }
        override fun release() {
            if (owned) recycle(node)
        }
    }
}
