package com.dremarc.zafiro.domain.model

/** Proveedores externos para chat simple. El orden del enum es el orden de prueba: los de pago, al final. */
enum class FreeProvider(
    val label: String,
    val keyPageUrl: String,
    val defaultModel: String,
    /** true: cada respuesta consume saldo del usuario. */
    val paid: Boolean = false,
) {
    GROQ("Groq", "https://console.groq.com/keys", "openai/gpt-oss-120b"),
    GEMINI("Gemini", "https://aistudio.google.com/apikey", "gemini-3.8-flash"),
    NVIDIA("NVIDIA", "https://build.nvidia.com/settings/api-keys", "nvidia/nemotron-3.5-bolt-e4b"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/settings/keys", "google/gemma-4-31b-it:free"),
    GROK("Grok", "https://console.x.ai/team/default/api-keys", "grok-4.3", paid = true),
}

/** Clave y modelo de un proveedor gratis. La clave nunca aparece en toString. */
data class FreeProviderSettings(
    val apiKey: String = "",
    val model: String = "",
) {
    override fun toString(): String =
        "FreeProviderSettings(apiKey=${if (apiKey.isBlank()) "vacía" else "***"}, model=$model)"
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
