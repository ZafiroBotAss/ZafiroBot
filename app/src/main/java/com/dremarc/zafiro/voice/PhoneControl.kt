package com.dremarc.zafiro.voice

data class NotificationInfo(
    val app: String,
    val title: String,
    val text: String,
    val timeMillis: Long = 0L,
)

/**
 * Control del teléfono más allá de los intents estándar. Lo implementará el servicio de
 * accesibilidad; mientras tanto se usa [NoOpPhoneControl].
 */
interface PhoneControl {
    val isAvailable: Boolean
    fun readScreen(): String
    fun clickByText(text: String): Boolean
    fun typeText(text: String): Boolean
    fun performBack(): Boolean
    fun performHome(): Boolean
    fun readNotifications(): List<NotificationInfo>
}

object NoOpPhoneControl : PhoneControl {
    override val isAvailable: Boolean = false
    override fun readScreen(): String = ""
    override fun clickByText(text: String): Boolean = false
    override fun typeText(text: String): Boolean = false
    override fun performBack(): Boolean = false
    override fun performHome(): Boolean = false
    override fun readNotifications(): List<NotificationInfo> = emptyList()
}
