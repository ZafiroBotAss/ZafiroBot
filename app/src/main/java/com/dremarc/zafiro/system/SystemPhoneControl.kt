package com.dremarc.zafiro.system

import android.content.Context
import com.dremarc.zafiro.voice.PhoneControl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import com.dremarc.zafiro.voice.NotificationInfo as VoiceNotification

/** [PhoneControl] real: accesibilidad vía [SystemBridge] y notificaciones vía [NotificationStore]. */
class SystemPhoneControl(context: Context) : PhoneControl {
    private val app = context.applicationContext

    override val isAvailable: Boolean get() = SystemBridge.isConnected.value
    override val canReadNotifications: Boolean get() = NotificationStore.isConnected.value
    override fun readScreen(): String = SystemBridge.readScreen()
    override fun clickByText(text: String, exact: Boolean): Boolean = SystemBridge.clickByText(text, exact)
    override fun typeText(text: String): Boolean = SystemBridge.typeText(text)
    override fun performBack(): Boolean = SystemBridge.back()
    override fun performHome(): Boolean = SystemBridge.home()
    override fun activePackage(): String? = SystemBridge.activePackage()

    override fun readNotifications(): List<VoiceNotification> =
        if (!canReadNotifications) emptyList()
        else NotificationStore.buffer.snapshot().map { VoiceNotification(it.app, it.title, it.text, it.timeMillis) }

    override suspend fun sendMessageViaApp(packageName: String, contact: String, message: String, confirmedSend: Boolean): Boolean =
        SystemBridge.sendMessageViaApp(app, packageName, contact, message, confirmedSend).status == SendStatus.SENT

    companion object {
        /** Emite true mientras haya accesibilidad o acceso a notificaciones conectados. */
        fun anyConnected(): Flow<Boolean> =
            combine(SystemBridge.isConnected, NotificationStore.isConnected) { a, n -> a || n }
    }
}
