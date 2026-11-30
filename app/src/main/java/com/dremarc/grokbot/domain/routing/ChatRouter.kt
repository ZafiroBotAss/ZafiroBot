package com.dremarc.grokbot.domain.routing

import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.model.Attachment
import com.dremarc.grokbot.domain.model.ChatMessage
import com.dremarc.grokbot.domain.model.FreeProvider
import com.dremarc.grokbot.domain.model.Role
import com.dremarc.grokbot.domain.model.freeSettingsFor

sealed interface ChatRoute {
    /** Claude: API con clave o Claude Code, como antes. */
    data object Claude : ChatRoute

    /** Proveedores gratis con clave, en orden de prueba. Si todos fallan, Claude. */
    data class Free(val providers: List<FreeProvider>) : ChatRoute
}

/** Marca visible al final de una respuesta: de qué fuente sale. */
object ResponseMarks {
    const val GOOGLE = "Mi Google"

    fun via(name: String): String = "\n\n_vía ${name}_"

    /** Va delante del texto: así queda aunque la respuesta se detenga o falle a medias. */
    const val GOOGLE_HEADER = "_vía ${GOOGLE}_\n\n"

    fun isGoogle(text: String): Boolean = text.contains("_vía ${GOOGLE}_")
}

/** Decide la ruta de un mensaje solo con ajustes, historial y adjuntos (sin coste de IA). */
object ChatRouter {
    fun route(
        settings: AppSettings,
        history: List<ChatMessage>,
        attachments: List<Attachment>,
    ): ChatRoute {
        val providers = FreeProvider.values().filter { settings.freeSettingsFor(it).apiKey.isNotBlank() }
        val needsClaude = settings.googleEnabled ||
            settings.webSearchEnabled ||
            !settings.freeAiEnabled ||
            providers.isEmpty() ||
            attachments.any { it is Attachment.Image || it is Attachment.Pdf } ||
            // Datos de Google nunca se envían a un proveedor gratis.
            history.any { it.role == Role.ASSISTANT && ResponseMarks.isGoogle(it.text) }
        return if (needsClaude) ChatRoute.Claude else ChatRoute.Free(providers)
    }
}
