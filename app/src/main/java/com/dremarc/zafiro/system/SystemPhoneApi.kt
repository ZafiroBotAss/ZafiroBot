package com.dremarc.zafiro.system

/**
 * Espejo de `com.dremarc.zafiro.voice.PhoneControl`. Para integrar: hacer que `SystemPhoneControl`
 * implemente la interfaz real (mismos miembros) o envolverla en un adaptador de cinco líneas.
 */
interface SystemPhoneApi {
    val isAvailable: Boolean
    fun readScreen(): String
    fun clickByText(text: String): Boolean
    fun typeText(text: String): Boolean
    fun performBack()
    fun performHome()
    fun readNotifications(): List<NotificationInfo>
}

class SystemPhoneControl : SystemPhoneApi {
    override val isAvailable: Boolean get() = SystemBridge.isConnected.value
    override fun readScreen(): String = SystemBridge.readScreen()
    override fun clickByText(text: String): Boolean = SystemBridge.clickByText(text)
    override fun typeText(text: String): Boolean = SystemBridge.typeText(text)
    override fun performBack() {
        SystemBridge.back()
    }

    override fun performHome() {
        SystemBridge.home()
    }

    override fun readNotifications(): List<NotificationInfo> = NotificationStore.buffer.snapshot()
}
