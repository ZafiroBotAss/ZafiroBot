package com.dremarc.zafiro.data.whatsapp

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.system.SensitiveAppsStore

private val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
private const val EXTRA_IS_GROUP = "android.isGroupConversation"

/** Acción de la notificación que admite texto libre: es la única vía para responder. */
internal class ReplyAction(val action: Notification.Action, val input: RemoteInput)

/** Recibe las notificaciones del teléfono y descarta todo lo que no sea de WhatsApp. */
class WhatsAppListenerService : NotificationListenerService() {

    private val controller get() = (application as ZafiroApplication).container.whatsApp

    override fun onListenerConnected() {
        controller.connected { syncActive() }
    }

    override fun onListenerDisconnected() {
        controller.connected(null)
        if (controller.state.value.enabled) {
            requestRebind(ComponentName(this, WhatsAppListenerService::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = read(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName in PACKAGES) controller.removed(sbn.key)
    }

    /** Lee las notificaciones activas y descarta los chats que ya no tienen ninguna. */
    private fun syncActive() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        active.forEach(::read)
        controller.sync(active.filter { it.packageName in PACKAGES }.map { it.key }.toSet())
    }

    private fun read(sbn: StatusBarNotification) {
        if (sbn.packageName !in PACKAGES || !controller.state.value.enabled) return
        // Si el usuario marcó WhatsApp como app sensible, no se captura nada de sus notificaciones.
        if (SensitiveAppsStore.get(this).shouldIgnoreNotification(sbn.packageName)) return
        val notification = sbn.notification
        if (notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        val reply = replyAction(notification)

        val extras = notification.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val title = cleanTitle(
            (style?.conversationTitle ?: extras.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty(),
        )
        // Sin respuesta rápida solo se acepta una conversación real, no avisos de la app.
        if (title.isBlank() || reply == null && style?.messages.isNullOrEmpty()) return
        val isGroup = style?.isGroupConversation == true || extras.getBoolean(EXTRA_IS_GROUP)
        val messages = style?.messages.orEmpty().mapNotNull { message ->
            val text = message.text?.toString().orEmpty()
            if (text.isBlank()) return@mapNotNull null
            val person = message.person
            // El autor propio llega sin persona o con la misma identidad que el estilo.
            val own = person == null || person.name == style?.user?.name
            WaMessage(if (own) null else person?.name?.toString() ?: title, text, message.timestamp)
        }.ifEmpty {
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            if (text.isBlank()) return
            listOf(fallbackMessage(title, text, isGroup, notification.`when`))
        }
        controller.received(WaChat(sbn.key, title, isGroup, messages, canReply = reply != null), reply)
    }

    private fun replyAction(notification: Notification): ReplyAction? {
        val actions = notification.actions.orEmpty().toList() +
            Notification.WearableExtender(notification).actions
        return actions.firstNotNullOfOrNull { action ->
            action.remoteInputs?.firstOrNull { it.allowFreeFormInput }?.let { ReplyAction(action, it) }
        }
    }
}
