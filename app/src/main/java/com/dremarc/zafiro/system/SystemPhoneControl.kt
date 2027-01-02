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
    override fun typeText(text: String, submit: Boolean): Boolean = SystemBridge.typeText(text, submit)
    override fun performBack(): Boolean = SystemBridge.back()
    override fun performHome(): Boolean = SystemBridge.home()
    override fun activePackage(): String? = SystemBridge.activePackage()

    override val canTakeScreenshot: Boolean get() = SystemBridge.canTakeScreenshot
    override fun currentPackage(): String? = SystemBridge.currentPackage()
    override fun isScreenActionAllowed(packageName: String?): Boolean = SystemBridge.isScreenActionAllowed(packageName)
    override suspend fun tapAt(relX: Int, relY: Int): ScreenActionResult = SystemBridge.tapAt(relX, relY)
    override suspend fun longPressAt(relX: Int, relY: Int, durationMs: Long): ScreenActionResult =
        SystemBridge.longPress(relX, relY, durationMs)
    override suspend fun doubleTapAt(relX: Int, relY: Int): ScreenActionResult = SystemBridge.doubleTap(relX, relY)
    override suspend fun swipe(relX1: Int, relY1: Int, relX2: Int, relY2: Int, durationMs: Long): ScreenActionResult =
        SystemBridge.swipe(relX1, relY1, relX2, relY2, durationMs)
    override fun performRecents(): Boolean = SystemBridge.recents()
    override suspend fun captureScreen(): ScreenshotResult = SystemBridge.screenshotJpeg()
    override fun screenElements(): List<ScreenElement> = SystemBridge.nodesWithBounds()

    override fun readNotifications(): List<VoiceNotification> =
        if (!canReadNotifications) emptyList()
        else NotificationStore.buffer.snapshot()
            .filterNot { SensitiveAppsStore.get(app).shouldIgnoreNotification(it.packageName) }
            .map { VoiceNotification(it.app, it.title, it.text, it.timeMillis) }

    override suspend fun sendMessageViaApp(packageName: String, contact: String, message: String, confirmedSend: Boolean): Boolean =
        SystemBridge.sendMessageViaApp(app, packageName, contact, message, confirmedSend).status.let {
            it == SendStatus.SENT || (!confirmedSend && it == SendStatus.READY_TO_SEND)
        }

    companion object {
        /** Emite true mientras haya accesibilidad o acceso a notificaciones conectados. */
        fun anyConnected(): Flow<Boolean> =
            combine(SystemBridge.isConnected, NotificationStore.isConnected) { a, n -> a || n }
    }
}
