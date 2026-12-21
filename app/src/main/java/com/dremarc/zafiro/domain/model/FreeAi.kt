package com.dremarc.zafiro.domain.model

/**
 * Proveedores para chat simple. El orden del enum es el orden de prueba: LOCAL (llama-server en el teléfono)
 * va el último, así Automático lo prueba después de la nube. [keyPageUrl] null: no hay página de clave.
 */
enum class FreeProvider(
    val label: String,
    val keyPageUrl: String?,
    val defaultModel: String,
    /** true: cada respuesta consume saldo del usuario. */
    val paid: Boolean = false,
) {
    GROQ("Groq", "https://console.groq.com/keys", "openai/gpt-oss-120b"),
    GEMINI("Gemini", "https://aistudio.google.com/apikey", "gemini-3.8-flash"),
    NVIDIA("NVIDIA", "https://build.nvidia.com/settings/api-keys", "nvidia/nemotron-3.5-bolt-e4b"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/settings/keys", "google/gemma-4-31b-it:free"),
    GROK("Grok", "https://console.x.ai/team/default/api-keys", "grok-4.3", paid = true),
    LOCAL("Local", null, "gemma-3-1b-it"),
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
    val stored = freeAi[provider] ?: FreeProviderSettings()
    return stored.copy(model = stored.model.ifBlank { provider.defaultModel })
}

fun AppSettings.withFreeProvider(
    provider: FreeProvider,
    transform: (FreeProviderSettings) -> FreeProviderSettings,
): AppSettings = copy(freeAi = freeAi + (provider to transform(freeAi[provider] ?: FreeProviderSettings())))
