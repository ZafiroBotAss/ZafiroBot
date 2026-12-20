package com.dremarc.zafiro.voice

enum class MessageChannel { WHATSAPP, SMS }

/** Acción que Zafiro entiende a partir de la voz. */
sealed interface VoiceCommand {
    data class OpenApp(val name: String) : VoiceCommand
    data class OpenUrl(val site: String, val browser: String? = null, val url: String? = null) : VoiceCommand

    /** [number] se rellena al resolver el contacto; [target] es lo que dijo el usuario. */
    data class Call(val target: String, val number: String? = null, val displayName: String? = null) : VoiceCommand

    data class SendMessage(
        val channel: MessageChannel,
        val contact: String,
        val text: String,
        val number: String? = null,
        val displayName: String? = null,
    ) : VoiceCommand

    data class SetAlarm(val hour: Int, val minute: Int, val label: String = "") : VoiceCommand
    data class SetTimer(val seconds: Int, val label: String = "") : VoiceCommand
    data class Navigate(val destination: String) : VoiceCommand
    data class WebSearch(val query: String) : VoiceCommand
    data class PlayMusic(val query: String, val app: String = "") : VoiceCommand
    data class PlayVideo(val channel: String, val query: String = "", val latest: Boolean = true) : VoiceCommand
    data object ListApps : VoiceCommand
    data object ReadNotifications : VoiceCommand
    data class AddReminder(val text: String) : VoiceCommand
    data object ListReminders : VoiceCommand

    /** Respuesta hablada de la IA cuando no hay nada que ejecutar. */
    data class Reply(val text: String) : VoiceCommand

    data class Unknown(val heard: String) : VoiceCommand

    data class ModMacro(val modId: String, val steps: List<VoiceCommand>) : VoiceCommand
}

/** Todo lo que envía algo a otra persona o llama exige confirmación antes de ejecutarse. */
fun VoiceCommand.requiresConfirmation(): Boolean =
    this is VoiceCommand.Call || this is VoiceCommand.SendMessage
