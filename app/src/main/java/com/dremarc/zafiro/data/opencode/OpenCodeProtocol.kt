package com.dremarc.zafiro.data.opencode

import com.dremarc.zafiro.data.linux.envName
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.model.freeSettingsFor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val HISTORY_MESSAGES = 20
private const val HISTORY_CHARS = 12_000

/** El prompt va como un solo argumento: Linux limita cada uno a 128 KiB. */
private const val FILES_CHARS = 60_000

/** Identificador del proveedor en OpenCode (models.dev). Null: OpenCode no conoce ese proveedor. */
internal val FreeProvider.openCodeId: String?
    get() = when (this) {
        FreeProvider.GROQ -> "groq"
        FreeProvider.GEMINI -> "google"
        FreeProvider.NVIDIA -> "nvidia"
        FreeProvider.OPENROUTER -> "openrouter"
        FreeProvider.GROK -> "xai"
        FreeProvider.OPENAI -> "openai"
        FreeProvider.MISTRAL -> "mistral"
        FreeProvider.DEEPSEEK -> "deepseek"
        FreeProvider.CEREBRAS -> "cerebras"
        FreeProvider.LOCAL -> null
    }

/** Primer proveedor, en el orden del enum, que OpenCode conoce y tiene alguna clave activa. */
internal fun openCodeProvider(settings: AppSettings): FreeProvider? =
    FreeProvider.values().firstOrNull {
        it.openCodeId != null && settings.freeAi[it]?.activeKeys?.isNotEmpty() == true
    }

/** Valor de `--model`: `proveedor/modelo`. */
internal fun openCodeModel(settings: AppSettings): String? {
    val provider = openCodeProvider(settings) ?: return null
    val id = provider.openCodeId ?: return null
    return "$id/${settings.freeSettingsFor(provider).model}"
}

/** Primera clave activa de cada proveedor, solo para el entorno del proceso: nunca argumentos ni registros. */
internal fun openCodeEnv(settings: AppSettings): Map<String, String> {
    val env = LinkedHashMap<String, String>()
    FreeProvider.values().forEach { provider ->
        val key = settings.freeAi[provider]?.activeKeys?.firstOrNull() ?: return@forEach
        env[provider.envName] = key
        if (provider == FreeProvider.GEMINI) env["GOOGLE_GENERATIVE_AI_API_KEY"] = key
    }
    // Es un chat: sin editar ficheros, sin shell ni acceso a la web.
    env["OPENCODE_CONFIG_CONTENT"] = """{"permission":{"edit":"deny","bash":"deny","webfetch":"deny"}}"""
    return env
}

/** `opencode run --format json --model proveedor/modelo "<prompt>"`. La clave nunca va aquí. */
internal fun openCodeArgs(model: String, prompt: String): List<String> =
    listOf("opencode", "run", "--format", "json", "--model", model, prompt)

/** Instrucciones, historial reciente y mensaje actual en un solo texto (empieza siempre por letra). */
internal fun openCodePrompt(
    settings: AppSettings,
    history: List<ChatMessage>,
    userText: String,
    attachments: List<Attachment>,
): String {
    val previous = history.filter { it.text.isNotBlank() }
        .takeLast(HISTORY_MESSAGES)
        .joinToString("\n\n") { (if (it.role == Role.USER) "Usuario: " else "Asistente: ") + it.text }
        .takeLast(HISTORY_CHARS)
    val files = attachments.filterIsInstance<Attachment.Text>()
        .joinToString("") { "\n\nArchivo ${it.name}:\n${it.content}" }
        .take(FILES_CHARS)
    return buildString {
        append("Instrucciones: ").append(settings.systemPrompt).append("\n\n")
        if (previous.isNotEmpty()) append("Conversación previa, solo como contexto:\n\n").append(previous).append("\n\n")
        append("Mensaje actual:\n").append(userText).append(files)
    }
}

/** Una línea de `--format json`. */
internal sealed interface OpenCodeLine {
    data class Text(val text: String) : OpenCodeLine
    data class Error(val message: String) : OpenCodeLine
    data object Ignored : OpenCodeLine
}

private val json = Json { ignoreUnknownKeys = true }

internal fun parseOpenCodeLine(line: String): OpenCodeLine {
    if (!line.startsWith("{")) return OpenCodeLine.Ignored
    val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull() ?: return OpenCodeLine.Ignored
    return when (obj.string("type")) {
        "text" -> {
            val text = obj["part"]?.asObject()?.string("text").orEmpty()
            if (text.isEmpty()) OpenCodeLine.Ignored else OpenCodeLine.Text(text)
        }
        "error" -> {
            val error = obj["error"]?.asObject()
            val message = error?.get("data")?.asObject()?.string("message")
                ?: error?.string("message")
                ?: error?.string("name")
                ?: "error de OpenCode"
            OpenCodeLine.Error(message.take(300))
        }
        else -> OpenCodeLine.Ignored
    }
}

private fun JsonObject.string(key: String): String? = this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

private fun kotlinx.serialization.json.JsonElement.asObject(): JsonObject? = this as? JsonObject
