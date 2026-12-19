package com.dremarc.zafiro.voice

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
    fun typeText(text: String): Boolean
    fun performBack(): Boolean
    fun performHome(): Boolean
    fun readNotifications(): List<NotificationInfo>

    /** Paquete de la ventana activa, o null si no se puede saber. */
    fun activePackage(): String?

    /**
     * Abre [packageName], busca [contact] y escribe [message]. Solo pulsa Enviar si [confirmedSend]
     * es true, y eso solo debe pasar tras la confirmación explícita del usuario. Devuelve true si se envió.
     */
    suspend fun sendMessageViaApp(packageName: String, contact: String, message: String, confirmedSend: Boolean): Boolean
}

object NoOpPhoneControl : PhoneControl {
    override val isAvailable: Boolean = false
    override val canReadNotifications: Boolean = false
    override fun readScreen(): String = ""
    override fun clickByText(text: String, exact: Boolean): Boolean = false
    override fun typeText(text: String): Boolean = false
    override fun performBack(): Boolean = false
    override fun performHome(): Boolean = false
    override fun readNotifications(): List<NotificationInfo> = emptyList()
    override fun activePackage(): String? = null
    override suspend fun sendMessageViaApp(packageName: String, contact: String, message: String, confirmedSend: Boolean): Boolean = false
}
