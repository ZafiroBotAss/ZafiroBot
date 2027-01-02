package com.dremarc.zafiro.voice

enum class MessageChannel { WHATSAPP, SMS }

/** Controles de lo que ya suena: sin confirmación, no mandan nada a nadie. */
enum class MediaAction { PAUSE, RESUME, NEXT, PREVIOUS, STOP, RESTART, VOLUME_UP, VOLUME_DOWN, MUTE, UNMUTE, WHAT_PLAYING }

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
    data class MediaControl(val action: MediaAction) : VoiceCommand
    data class PlayVideo(val channel: String, val query: String = "", val latest: Boolean = true) : VoiceCommand
    data object ListApps : VoiceCommand

    /** Cronómetro propio (sin internet). */
    data class Stopwatch(val action: com.dremarc.zafiro.voice.stopwatch.StopwatchCommand) : VoiceCommand

    /** Pregunta que se responde en el teléfono, sin IA: hora, fecha, batería, cuentas, calendario. */
    data class LocalAsk(val question: com.dremarc.zafiro.voice.local.LocalQuestion) : VoiceCommand

    /** Leer o responder chats de WhatsApp por voz, solo en el teléfono y sin IA. */
    data class WhatsAppVoice(val command: com.dremarc.zafiro.data.whatsapp.voice.WhatsAppVoiceCommand) : VoiceCommand
    data object ReadNotifications : VoiceCommand
    data class AddReminder(val text: String) : VoiceCommand
    data object ListReminders : VoiceCommand

    /** Respuesta hablada de la IA cuando no hay nada que ejecutar. */
    data class Reply(val text: String) : VoiceCommand

    data class Unknown(val heard: String) : VoiceCommand

    data class ModMacro(val modId: String, val steps: List<VoiceCommand>) : VoiceCommand

    /** Pasos dentro de una app de la lista permitida; cada paso pide su propio sí. */
    data class AppControl(val app: String, val steps: List<AppStep>) : VoiceCommand
}

/** Todo lo que envía algo a otra persona o llama exige confirmación antes de ejecutarse. */
fun VoiceCommand.requiresConfirmation(): Boolean =
    this is VoiceCommand.Call || this is VoiceCommand.SendMessage || this is VoiceCommand.AppControl

/**
 * Si el resultado hablado puede llevar mensajes, contactos, notificaciones u otros datos personales.
 * Lista cerrada: una orden nueva se considera privada hasta que se decida aquí.
 */
fun VoiceCommand.speaksPrivateText(): Boolean = when (this) {
    is VoiceCommand.Reply, is VoiceCommand.OpenApp, is VoiceCommand.OpenUrl, is VoiceCommand.WebSearch,
    is VoiceCommand.PlayMusic, is VoiceCommand.PlayVideo, is VoiceCommand.Navigate, is VoiceCommand.MediaControl,
    is VoiceCommand.SetAlarm, is VoiceCommand.SetTimer, is VoiceCommand.Stopwatch,
    -> false
    // Hora, fecha, batería y cuentas no son privadas; el calendario sí. WhatsApp cae en «privado» (else).
    is VoiceCommand.LocalAsk -> question is com.dremarc.zafiro.voice.local.LocalQuestion.Calendar ||
        question is com.dremarc.zafiro.voice.local.LocalQuestion.Notes
    is VoiceCommand.ModMacro -> modId != AiActionParser.AI_PLAN || steps.any { it.speaksPrivateText() }
    else -> true
}
