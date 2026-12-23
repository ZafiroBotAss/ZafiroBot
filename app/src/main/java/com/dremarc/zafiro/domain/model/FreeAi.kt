package com.dremarc.zafiro.domain.model

/** Un proveedor de chat compatible con OpenAI: de los incluidos o añadido por el usuario. */
sealed interface ChatProvider {
    /** Lo que se guarda en [AppSettings.engine] al elegirlo. */
    val id: String
    val label: String
    val defaultModel: String

    /** true: cada respuesta puede consumir saldo del usuario. */
    val paid: Boolean
}

/** IA que el usuario añade desde el catálogo o a mano. Su clave nunca aparece en toString. */
data class CustomProvider(
    val uid: String,
    override val label: String,
    /** URL base ya validada, sin `/chat/completions`. */
    val url: String,
    val model: String,
    val apiKey: String,
    /** true: el usuario permite que Automático la use, después de las gratis incluidas. */
    val auto: Boolean = false,
) : ChatProvider {
    override val id: String get() = ID_PREFIX + uid
    override val defaultModel: String get() = model

    /** No se sabe si cobra: se trata como de pago salvo que el usuario active [auto]. */
    override val paid: Boolean get() = true

    override fun toString(): String =
        "CustomProvider(uid=$uid, label=$label, url=$url, model=$model, auto=$auto, " +
            "apiKey=${if (apiKey.isBlank()) "empty" else "set"})"

    companion object {
        const val ID_PREFIX = "custom:"
    }
}

/**
 * Proveedores incluidos para chat simple. El orden del enum es el orden de prueba: LOCAL (llama-server en el teléfono)
 * va el último, así Automático lo prueba después de la nube. [keyPageUrl] null: no hay página de clave.
 */
enum class FreeProvider(
    override val label: String,
    val keyPageUrl: String?,
    override val defaultModel: String,
    override val paid: Boolean = false,
) : ChatProvider {
    GROQ("Groq", "https://console.groq.com/keys", "openai/gpt-oss-120b"),
    GEMINI("Gemini", "https://aistudio.google.com/apikey", "gemini-3.8-flash"),
    NVIDIA("NVIDIA", "https://build.nvidia.com/settings/api-keys", "nvidia/nemotron-3.5-bolt-e4b"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/settings/keys", "google/gemma-4-31b-it:free"),
    GROK("Grok", "https://console.x.ai/team/default/api-keys", "grok-4.3", paid = true),
    OPENAI("OpenAI", "https://platform.openai.com/api-keys", "gpt-6-luna", paid = true),
    MISTRAL("Mistral", "https://console.mistral.ai/api-keys", "mistral-small-latest", paid = true),
    DEEPSEEK("DeepSeek", "https://platform.deepseek.com/api_keys", "deepseek-flash", paid = true),
    CEREBRAS("Cerebras", "https://cloud.cerebras.ai", "qwen-3.8-27b", paid = true),
    LOCAL("Local", null, "gemma-3-1b-it"),
    ;

    override val id: String get() = name
}

/** Claves y modelo de un proveedor gratis. Las claves nunca aparecen en toString. */
data class FreeProviderSettings(
    val apiKeys: List<String> = emptyList(),
    val model: String = "",
) {
    /** Primera clave no vacía; para comprobar si hay clave y para la Terminal. */
    val apiKey: String get() = apiKeys.firstOrNull { it.isNotBlank() }.orEmpty()

    /** Claves recortadas, sin vacías ni repetidas, en orden. */
    val activeKeys: List<String> get() = apiKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    override fun toString(): String =
        "FreeProviderSettings(apiKeys=${activeKeys.size}, model=$model)"
}

/** Ajustes del proveedor con el modelo por defecto si el usuario lo dejó vacío. */
fun AppSettings.freeSettingsFor(provider: FreeProvider): FreeProviderSettings {
    val native = NativeLocal.engine
    if (provider == FreeProvider.LOCAL && native != null) return FreeProviderSettings(listOf(native.apiKey), native.model)
    val stored = freeAi[provider] ?: FreeProviderSettings()
    return stored.copy(model = stored.model.ifBlank { provider.defaultModel })
}

fun AppSettings.freeSettingsFor(provider: ChatProvider): FreeProviderSettings = when (provider) {
    is FreeProvider -> freeSettingsFor(provider)
    is CustomProvider -> FreeProviderSettings(listOf(provider.apiKey), provider.model)
}

/** Incluidos (en orden de prueba) y después los añadidos por el usuario. */
fun AppSettings.chatProviders(): List<ChatProvider> = FreeProvider.values().toList<ChatProvider>() + customProviders

/** El proveedor elegido en [AppSettings.engine], o null si es otra cosa o ya no existe. */
fun AppSettings.chosenProvider(): ChatProvider? = chatProviders().firstOrNull { it.id == engine }

fun AppSettings.withFreeProvider(
    provider: FreeProvider,
    transform: (FreeProviderSettings) -> FreeProviderSettings,
): AppSettings = copy(freeAi = freeAi + (provider to transform(freeAi[provider] ?: FreeProviderSettings())))
