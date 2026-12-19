package com.dremarc.zafiro.mods

import com.dremarc.zafiro.i18n.tr

object ModPermissions {
    const val VOICE_COMMANDS = "voice.commands"
    const val AI_PLANNER = "ai.planner"
    const val NETWORK_PREFIX = "network:"
    const val SCREEN_PREFIX = "screen."

    private val HOST = Regex("""^(?=.{1,253}$)[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$""")

    fun host(name: String): String? =
        name.takeIf { it.startsWith(NETWORK_PREFIX) }?.removePrefix(NETWORK_PREFIX)?.takeIf { HOST.matches(it) }

    fun problem(name: String): String? = when {
        name == VOICE_COMMANDS || name == AI_PLANNER -> null
        name.startsWith(NETWORK_PREFIX) ->
            if (host(name) == null) tr("Permiso de red no válido: {0}. Usa network:dominio.com sin comodines.", name) else null
        name.startsWith(SCREEN_PREFIX) ->
            tr("Los permisos de pantalla ({0}) aún no están disponibles en esta versión de Zafiro.", name)
        else -> tr("Permiso desconocido: {0}", name)
    }

    fun describe(name: String): String = when {
        name == VOICE_COMMANDS -> tr("Añadir órdenes de voz que abren apps, webs, música, alarmas y otras acciones de Zafiro. Las llamadas y los mensajes siempre piden confirmación.")
        name == AI_PLANNER -> tr("Enseñar acciones nuevas a la IA que interpreta tus órdenes de voz.")
        host(name) != null -> tr("Conectarse a {0}.", host(name))
        else -> name
    }

    fun label(permission: ModPermission): String =
        if (permission.optional) tr("{0} (opcional)", describe(permission.name)) else describe(permission.name)
}
