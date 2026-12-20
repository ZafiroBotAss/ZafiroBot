package com.dremarc.zafiro.voice

import com.dremarc.zafiro.system.ScreenActionPolicy
import com.dremarc.zafiro.system.ScreenActionResult
import com.dremarc.zafiro.system.ScreenElement
import com.dremarc.zafiro.system.ScreenshotFailure
import com.dremarc.zafiro.system.ScreenshotResult

data class NotificationInfo(
    val app: String,
    val title: String,
    val text: String,
    val timeMillis: Long = 0L,
)

/**
 * Control del teléfono más allá de los intents estándar. La implementación real es
 * `system.SystemPhoneControl` (accesibilidad + notificaciones); sin permisos se usa [NoOpPhoneControl].
 */
interface PhoneControl {
    /** El servicio de accesibilidad está conectado. */
    val isAvailable: Boolean

    /** El acceso a notificaciones está concedido y conectado. */
    val canReadNotifications: Boolean
    fun readScreen(): String
    /** Con [exact] solo pulsa elementos no editables cuyo texto o descripción sea exactamente [text]. */
    fun clickByText(text: String, exact: Boolean = false): Boolean
    /** Con [submit] pulsa Enter del teclado (buscar/enviar) tras escribir. */
    fun typeText(text: String, submit: Boolean = false): Boolean
    fun performBack(): Boolean
    fun performHome(): Boolean
    fun readNotifications(): List<NotificationInfo>

    /** Paquete de la ventana activa, o null si no se puede saber. */
    fun activePackage(): String?

    /**
     * Abre [packageName], busca [contact] y escribe [message]. Solo pulsa Enviar si [confirmedSend]
     * es true, y eso solo debe pasar tras la confirmación explícita del usuario. Devuelve true si se envió o, con
     * [confirmedSend] false, si el mensaje quedó escrito.
     */
    suspend fun sendMessageViaApp(packageName: String, contact: String, message: String, confirmedSend: Boolean): Boolean

    val canTakeScreenshot: Boolean get() = false
    fun currentPackage(): String? = activePackage()
    fun isScreenActionAllowed(packageName: String? = currentPackage()): Boolean =
        isAvailable && ScreenActionPolicy.isScreenActionAllowed(packageName)
    suspend fun tapAt(relX: Int, relY: Int): ScreenActionResult = ScreenActionResult.UNAVAILABLE
    suspend fun longPressAt(relX: Int, relY: Int, durationMs: Long = 1000): ScreenActionResult = ScreenActionResult.UNAVAILABLE
    suspend fun doubleTapAt(relX: Int, relY: Int): ScreenActionResult = ScreenActionResult.UNAVAILABLE
    suspend fun swipe(relX1: Int, relY1: Int, relX2: Int, relY2: Int, durationMs: Long = 400): ScreenActionResult =
        ScreenActionResult.UNAVAILABLE
    fun performRecents(): Boolean = false
    suspend fun captureScreen(): ScreenshotResult = ScreenshotResult.Unavailable(ScreenshotFailure.NO_SERVICE)
    fun screenElements(): List<ScreenElement> = emptyList()
}

object NoOpPhoneControl : PhoneControl {
    override val isAvailable: Boolean = false
    override val canReadNotifications: Boolean = false
    override fun readScreen(): String = ""
    override fun clickByText(text: String, exact: Boolean): Boolean = false
    override fun typeText(text: String, submit: Boolean): Boolean = false
    override fun performBack(): Boolean = false
    override fun performHome(): Boolean = false
    override fun readNotifications(): List<NotificationInfo> = emptyList()
    override fun activePackage(): String? = null
    override suspend fun sendMessageViaApp(packageName: String, contact: String, message: String, confirmedSend: Boolean): Boolean = false
}
