package com.dremarc.zafiro.system

import com.dremarc.zafiro.voice.MessageChannel
import com.dremarc.zafiro.voice.VoiceCommand
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest

/**
 * Petición que llega por un enlace zafiro://accion?nombre=...&args={...}&token=...&id=...,
 * enviada por el servidor MCP del portátil (con `adb shell am start`). Todo enlace debe llevar la clave
 * que se muestra en Ajustes y solo se aceptan las acciones de [BridgeActions.NAMES].
 */
sealed interface BridgeRequest {
    val requestId: String

    data class Action(val name: String, val args: JsonObject, override val requestId: String) : BridgeRequest

    /** Enlace rechazado; el motivo se muestra y se escribe en logcat para el servidor MCP. */
    data class Rejected(val reason: String, override val requestId: String) : BridgeRequest

    companion object {
        fun parse(link: String, expectedToken: String, knownActions: Collection<String> = BridgeActions.NAMES): BridgeRequest {
            val uri = runCatching { URI(link) }.getOrNull()
                ?: return Rejected("Enlace no válido", "")
            val params = runCatching { query(uri.rawQuery) }.getOrNull()
                ?: return Rejected("Enlace no válido", "")
            val id = params["id"].orEmpty().take(64).filter { it.isLetterOrDigit() || it == '-' }
            if (uri.scheme != "zafiro") return Rejected("Esquema no válido", id)
            if (expectedToken.isBlank() || !sameToken(params["token"].orEmpty(), expectedToken)) {
                return Rejected("Clave incorrecta: copia la clave de Ajustes > Asistente de voz > Conexión con Claude Code", id)
            }
            if (uri.host != "accion") return Rejected("Ruta desconocida: ${uri.host}", id)
            val name = params["nombre"].orEmpty()
            if (name !in knownActions) return Rejected("Acción desconocida: $name", id)
            val args = params["args"]?.takeIf { it.isNotBlank() }?.let {
                runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull()
                    ?: return Rejected("Los argumentos no son un objeto JSON", id)
            } ?: JsonObject(emptyMap())
            return Action(name, args, id)
        }

        private fun query(raw: String?): Map<String, String> {
            if (raw.isNullOrEmpty()) return emptyMap()
            return raw.split('&').mapNotNull { pair ->
                val key = pair.substringBefore('=', "")
                if (key.isEmpty()) return@mapNotNull null
                decode(key) to decode(pair.substringAfter('=', ""))
            }.toMap()
        }

        /** Solo se decodifican los %XX; un '+' literal sigue siendo '+' (el servidor MCP usa %20 para los espacios). */
        private fun decode(value: String): String = URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")

        /** Comparación en tiempo constante para que la clave no se pueda adivinar midiendo tiempos. */
        internal fun sameToken(given: String, expected: String): Boolean =
            MessageDigest.isEqual(given.toByteArray(), expected.toByteArray())
    }
}

/** Resultado de convertir una acción del puente en una orden de voz. */
sealed interface BridgeCommand {
    data class Ready(val command: VoiceCommand) : BridgeCommand
    data class Invalid(val reason: String) : BridgeCommand
}

/**
 * Lista cerrada de acciones que el puente puede lanzar. Cada una se convierte en la misma [VoiceCommand]
 * que produce la voz, de modo que pasa por [com.dremarc.zafiro.voice.ConfirmationGate] igual que ella.
 */
object BridgeActions {
    val NAMES: Set<String> = setOf(
        "abrir_app",
        "llamar",
        "whatsapp_mensaje",
        "sms_mensaje",
        "reproducir_musica",
        "poner_alarma",
        "poner_temporizador",
        "abrir_mapa",
        "buscar_en_navegador",
        "listar_apps",
        "leer_notificaciones",
    )

    private const val MAX_TEXT = 1_000
    private const val MAX_SECONDS = 24 * 3600
    private val PHONE = Regex("""\+?[0-9 ()\-]{3,24}""")

    fun toCommand(name: String, args: JsonObject): BridgeCommand = when (name) {
        "abrir_app" -> text(args, "nombre")?.let { ready(VoiceCommand.OpenApp(it)) } ?: missing("nombre")
        "llamar" -> contact(args)?.let { (target, number) ->
            ready(VoiceCommand.Call(target = target, number = number, displayName = target.takeIf { number == null || it != number }))
        } ?: missing("contacto o telefono")
        "whatsapp_mensaje" -> message(args, MessageChannel.WHATSAPP)
        "sms_mensaje" -> message(args, MessageChannel.SMS)
        "reproducir_musica" -> text(args, "consulta")?.let { ready(VoiceCommand.PlayMusic(it, text(args, "app").orEmpty())) } ?: missing("consulta")
        "poner_alarma" -> {
            val hour = number(args, "hora")
            val minute = number(args, "minuto") ?: 0
            if (hour == null || hour !in 0..23 || minute !in 0..59) Invalid("Hora no válida (hora 0-23, minuto 0-59)")
            else ready(VoiceCommand.SetAlarm(hour, minute, text(args, "etiqueta").orEmpty()))
        }
        "poner_temporizador" -> {
            val seconds = number(args, "segundos")
            if (seconds == null || seconds !in 1..MAX_SECONDS) Invalid("Segundos no válidos (1 a $MAX_SECONDS)")
            else ready(VoiceCommand.SetTimer(seconds, text(args, "etiqueta").orEmpty()))
        }
        "abrir_mapa" -> text(args, "destino")?.let { ready(VoiceCommand.Navigate(it)) } ?: missing("destino")
        "buscar_en_navegador" -> text(args, "consulta")?.let { ready(VoiceCommand.WebSearch(it)) } ?: missing("consulta")
        "listar_apps" -> ready(VoiceCommand.ListApps)
        "leer_notificaciones" -> ready(VoiceCommand.ReadNotifications)
        else -> Invalid("Acción desconocida: $name")
    }

    private fun Invalid(reason: String) = BridgeCommand.Invalid(reason)
    private fun ready(command: VoiceCommand) = BridgeCommand.Ready(command)
    private fun missing(field: String) = Invalid("Falta o no es válido: $field")

    private fun text(args: JsonObject, key: String): String? =
        (args[key] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TEXT)

    private fun number(args: JsonObject, key: String): Int? = (args[key] as? JsonPrimitive)?.content?.trim()?.toIntOrNull()

    /** Teléfono (solo si tiene forma de número) y/o nombre de contacto; el nombre se resuelve después en la app. */
    private fun contact(args: JsonObject): Pair<String, String?>? {
        val phone = text(args, "telefono")?.takeIf { PHONE.matches(it) }
        val name = text(args, "contacto")
        return when {
            phone != null -> (name ?: phone) to phone
            name != null -> name to null
            else -> null
        }
    }

    private fun message(args: JsonObject, channel: MessageChannel): BridgeCommand {
        val body = text(args, "mensaje") ?: return missing("mensaje")
        val (target, number) = contact(args) ?: return missing("contacto o telefono")
        return ready(VoiceCommand.SendMessage(channel, target, body, number, target.takeIf { number == null || it != number }))
    }
}
