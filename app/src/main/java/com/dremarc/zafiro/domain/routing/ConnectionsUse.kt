package com.dremarc.zafiro.domain.routing

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.i18n.tr

/** Conexiones encendidas y con sesión: servidores MCP y Canvas. */
data class ActiveConnections(val servers: Boolean = false, val canvas: Boolean = false)

/** Qué pasa con la pantalla Conexiones según quién responde. No cambia la ruta: solo la explica. */
enum class ConnectionsUse {
    /** API de Claude: servidores MCP y Canvas. */
    API,

    /** Claude Code con Extensiones: servidores MCP, sin Canvas. */
    EXTENSIONS,

    /** Con datos de Google delante no se conecta a terceros. */
    GOOGLE,
    NO_KEY,
    OTHER_AI;

    /** Aviso si algo de lo activo no se usa; null si se usa todo. */
    fun warning(active: ActiveConnections): String? = when {
        !active.servers && !active.canvas -> null
        this == API -> null
        this == EXTENSIONS -> if (active.canvas) tr("Canvas no se usa con Extensiones encendidas.") else null
        this == GOOGLE -> tr("Tus conexiones no se usan con Mi Google ni en un chat con datos de Google.")
        this == NO_KEY -> tr("Tus conexiones no se usan: falta tu clave de Anthropic en Ajustes.")
        else -> tr("Tus conexiones no se usan: responde otra IA. Elige Claude para usarlas.")
    }

    companion object {
        fun of(
            settings: AppSettings,
            history: List<ChatMessage> = emptyList(),
            attachments: List<Attachment> = emptyList(),
        ): ConnectionsUse = when {
            ChatRouter.route(settings, history, attachments) != ChatRoute.Claude -> OTHER_AI
            settings.googleEnabled || hasGoogleData(history) -> GOOGLE
            settings.extensionsEnabled -> EXTENSIONS
            settings.apiKey.isBlank() -> NO_KEY
            else -> API
        }

        fun hasGoogleData(history: List<ChatMessage>): Boolean =
            history.any { it.role == Role.ASSISTANT && ResponseMarks.isGoogle(it.text) }
    }
}
