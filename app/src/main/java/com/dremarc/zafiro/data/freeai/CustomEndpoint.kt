package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.FreeProvider
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * URL base de una IA añadida, normalizada; null si no vale. Solo HTTPS, salvo HTTP hacia 127.0.0.1
 * (lo mismo que permite network_security_config.xml). Sin usuario, consulta ni fragmento.
 */
fun normalizeBaseUrl(input: String): String? {
    val text = input.trim()
    if (text.any { it.isWhitespace() || it == '\\' }) return null
    val url = text.toHttpUrlOrNull() ?: return null
    if (!url.isHttps && url.host != "127.0.0.1") return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.query != null || url.fragment != null) return null
    return url.toString().trimEnd('/').removeSuffix("/chat/completions")
}

/** Host (y puerto, si no es el habitual) al que se enviará la clave, tal como lo resuelve el cliente HTTP. */
fun hostOf(baseUrl: String): String {
    val url = baseUrl.toHttpUrlOrNull() ?: return ""
    val standard = if (url.isHttps) 443 else 80
    return if (url.port == standard) url.host else "${url.host}:${url.port}"
}

/**
 * Nombre visible de una IA añadida; null si queda vacío o imita a una incluida o a las marcas de las respuestas
 * (se guardan en el texto y en el registro de uso).
 */
fun cleanProviderName(input: String): String? {
    val name = input.filterNot { it.isISOControl() || it == '_' }.trim().take(MAX_NAME).trim()
    val folded = name.lowercase()
    val reserved = FreeProvider.values().map { it.label.lowercase() } +
        listOf("opencode", "mi google", "extensiones")
    return name.takeIf { it.isNotEmpty() && folded !in reserved && !folded.startsWith("claude") }
}

private const val MAX_NAME = 40
