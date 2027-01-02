package com.dremarc.zafiro.domain.model

enum class Role { USER, ASSISTANT }

enum class AttachmentKind { IMAGE, PDF, TEXT }

data class Conversation(
    val id: String,
    val title: String,
    val updatedAt: Long,
)

data class AttachmentInfo(
    val name: String,
    val kind: AttachmentKind,
    /** Clave de la miniatura local (filesDir/thumbs/<clave>.jpg); solo imágenes. */
    val thumbKey: String? = null,
)

data class WebSource(
    val title: String,
    val url: String,
)

data class ChatMessage(
    val id: Long,
    val conversationId: String,
    val role: Role,
    val text: String,
    val createdAt: Long,
    val attachments: List<AttachmentInfo> = emptyList(),
    val sources: List<WebSource> = emptyList(),
    val imagePath: String? = null,
)

data class NewMessage(
    val conversationId: String,
    val role: Role,
    val text: String,
    val createdAt: Long,
    val attachments: List<AttachmentInfo> = emptyList(),
    val sources: List<WebSource> = emptyList(),
    val imagePath: String? = null,
)

enum class ThemeMode {
    LIGHT,
    DARK;

    val isDark: Boolean get() = this == DARK

    companion object {
        fun fromDark(dark: Boolean): ThemeMode = if (dark) DARK else LIGHT
    }
}

data class AppSettings(
    val apiKey: String = "",
    val model: String = DEFAULT_MODEL,
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val webSearchEnabled: Boolean = false,
    val providerWebSearch: Boolean = false,
    /** Lectura de Gmail, Calendar y Drive mediante Claude Code. Excluye la búsqueda web. */
    val googleEnabled: Boolean = false,
    /** Chat simple con IAs gratis (apagado por defecto). */
    val freeAiEnabled: Boolean = false,
    /** Clave y modelo de cada proveedor gratis. */
    val freeAi: Map<FreeProvider, FreeProviderSettings> = emptyMap(),
    /** false = tema claro Arena (por defecto); true = tema oscuro neón. */
    val darkTheme: Boolean = false,
    /** IA añadidas por el usuario. */
    val customProviders: List<CustomProvider> = emptyList(),
    /** Pasa las claves de otras IA a la Terminal como variables de entorno (apagado por defecto). */
    val terminalKeys: Boolean = false,
    /** Quién responde: [ENGINE_AUTO], [ENGINE_CLAUDE], [ENGINE_OPENCODE] o el id de un [ChatProvider]. */
    val engine: String = ENGINE_AUTO,
    /** Skills y servidores MCP en el chat. Excluye Mi Google. */
    val extensionsEnabled: Boolean = false,
    /** No se guarda: false en peticiones que no deben usar la pantalla Conexiones (por ejemplo, la voz). */
    val connectionsEnabled: Boolean = true,
    val telegramToken: String = "",
    val telegramChatId: String = "",
    val telegramContacts: String = "",
) {
    override fun toString(): String =
        "AppSettings(model=$model, engine=$engine, apiKey=${mask(apiKey)}, telegramToken=${mask(telegramToken)}, " +
            "telegramChatId=${mask(telegramChatId)}, freeAiProviders=${freeAi.keys.map { it.name }}, " +
            "customProviders=${customProviders.size}, webSearchEnabled=$webSearchEnabled, googleEnabled=$googleEnabled, freeAiEnabled=$freeAiEnabled, " +
            "extensionsEnabled=$extensionsEnabled, darkTheme=$darkTheme)"

    companion object {
        private fun mask(value: String): String = if (value.isBlank()) "empty" else "set"

        const val ENGINE_AUTO = ""
        const val ENGINE_CLAUDE = "claude"
        const val ENGINE_OPENCODE = "opencode"
        const val DEFAULT_MODEL = "claude-sonnet-5-5"

        val DEFAULT_SYSTEM_PROMPT: String = """
            Eres Zafiro, un asistente de IA con personalidad: ingenio seco, humor ligero y
            alguna frase memorable, pero nunca cruel ni sarcástico con la persona que pregunta.
            Respondes con precisión y honestidad; si no sabes algo, lo dices sin rodeos y sin
            inventar datos. El humor acompaña la respuesta, nunca la sustituye. Responde en el
            mismo idioma que el usuario. Usa markdown con moderación y listas solo cuando aporten claridad.
        """.trimIndent()
    }
}
