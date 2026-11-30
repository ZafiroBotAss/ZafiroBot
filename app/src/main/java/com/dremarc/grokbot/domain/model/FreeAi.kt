package com.dremarc.grokbot.domain.model

/** Proveedores con plan gratis. El orden del enum es el orden de prueba. */
enum class FreeProvider(
    val label: String,
    val keyPageUrl: String,
    val defaultModel: String,
) {
    GROQ("Groq", "https://console.groq.com/keys", "openai/gpt-oss-120b"),
    GEMINI("Gemini", "https://aistudio.google.com/apikey", "gemini-3.8-flash"),
    NVIDIA("NVIDIA", "https://build.nvidia.com/settings/api-keys", "google/gemma-3-12b-it"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/settings/keys", "google/gemma-4-31b-it:free"),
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
