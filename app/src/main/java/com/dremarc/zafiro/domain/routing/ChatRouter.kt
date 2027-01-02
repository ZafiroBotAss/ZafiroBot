package com.dremarc.zafiro.domain.routing

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.domain.model.chatProviders
import com.dremarc.zafiro.domain.model.chosenProvider
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.model.freeSettingsFor
import com.dremarc.zafiro.i18n.tr

sealed interface ChatRoute {
    /** Claude: API con clave o Claude Code, como antes. */
    data object Claude : ChatRoute

    /** Proveedores gratis con clave, en orden de prueba. Si todos fallan, Claude. */
    data class Free(
        val providers: List<ChatProvider>,
        /** true: el usuario eligió ese proveedor; si falla se muestra el error, no responde otro. */
        val strict: Boolean = false,
    ) : ChatRoute

    /** OpenCode (Terminal) con el primer proveedor que tenga clave. Si falla, error: nunca responde otro. */
    data object OpenCode : ChatRoute

    /** La IA elegida no se puede usar: se muestra [message], no responde otra. */
    data class Unavailable(val label: String, val message: String) : ChatRoute
}

/** Marca visible al final de una respuesta: de qué fuente sale. */
object ResponseMarks {
    const val GOOGLE = "Mi Google"

    const val NOTES = "\n\n_con notas de Zafiro-Memoria_"

    const val PHONE = "\n\n_con datos de tu teléfono_"

    /** La respuesta de la IA del teléfono llevó mensajes de WhatsApp guardados: no sale del teléfono. */
    const val WHATSAPP = "\n\n_con mensajes de WhatsApp_"

    fun usedLocalData(text: String): Boolean =
        text.contains(NOTES.trim()) || text.contains(PHONE.trim()) || text.contains(WHATSAPP.trim())

    fun withoutNotes(history: List<ChatMessage>): List<ChatMessage> = history.map {
        if (it.role == Role.ASSISTANT && usedLocalData(it.text)) it.copy(text = "…") else it
    }

    fun via(name: String): String = "\n\n_vía ${name}_"

    /** Va delante del texto: así queda aunque la respuesta se detenga o falle a medias. */
    const val GOOGLE_HEADER = "_vía ${GOOGLE}_\n\n"

    fun isGoogle(text: String): Boolean = text.contains("_vía ${GOOGLE}_")

    /** Respuesta en la que había servidores MCP conectados. */
    const val EXTENSIONS_HEADER = "_vía Extensiones_\n\n"

    /** Respuesta de la API con datos de la pantalla Conexiones (servidores MCP o Canvas). */
    const val CONNECTIONS_HEADER = "_vía Conexiones_\n\n"

    /** Puede contener datos privados: no se envía a una IA externa. */
    fun isPrivate(text: String): Boolean =
        isGoogle(text) || text.contains("_vía Extensiones_") || text.contains("_vía Conexiones_")
}

/** Decide la ruta de un mensaje solo con ajustes, historial y adjuntos (sin coste de IA). */
object ChatRouter {
    fun route(
        settings: AppSettings,
        history: List<ChatMessage>,
        attachments: List<Attachment>,
    ): ChatRoute {
        val providers = settings.chatProviders().filter { settings.freeSettingsFor(it).apiKey.isNotBlank() }
        val needsClaude = settings.googleEnabled ||
            settings.webSearchEnabled ||
            settings.extensionsEnabled ||
            attachments.any { it is Attachment.Image || it is Attachment.Pdf } ||
            // Datos de Google o de servidores MCP nunca se envían a un proveedor externo.
            history.any { it.role == Role.ASSISTANT && ResponseMarks.isPrivate(it.text) }
        if (needsClaude) return ChatRoute.Claude
        if (settings.engine == AppSettings.ENGINE_OPENCODE) return ChatRoute.OpenCode
        if (settings.engine != AppSettings.ENGINE_AUTO) {
            // Un proveedor cuya clave se borró no pasa a Claude ni a otro (podría ser de pago): se avisa.
            val chosen = settings.chosenProvider()
            if (chosen != null) {
                if (chosen !in providers) {
                    return ChatRoute.Unavailable(
                        chosen.label,
                        tr("{0} no tiene clave. Añade tu clave en Ajustes → IA y claves → Otras IA o elige otra IA.", chosen.label),
                    )
                }
                return ChatRoute.Free(listOf(chosen), strict = true)
            }
            // Una IA añadida y luego borrada: se avisa, no responde otra.
            if (settings.engine.startsWith(CustomProvider.ID_PREFIX)) {
                return ChatRoute.Unavailable(tr("IA borrada"), tr("La IA elegida ya no existe. Elige otra IA."))
            }
            return ChatRoute.Claude
        }
        // En automático los de pago solo responden si se eligen; los añadidos, si el usuario lo permitió, al final.
        val free = providers.filterNot { it.paid } + providers.filter { it is CustomProvider && it.auto }
        return when {
            settings.freeAiEnabled && free.isNotEmpty() -> ChatRoute.Free(free)
            else -> ChatRoute.Claude
        }
    }
}
