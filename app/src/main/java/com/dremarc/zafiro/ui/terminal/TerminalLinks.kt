package com.dremarc.zafiro.ui.terminal

private val HTTPS_URL = Regex("""https://[^\s"'<>`|]+""")

/**
 * El enlace a abrir: el último copiado por un programa (completo) o, si no hay,
 * el último que aparece en la terminal.
 */
internal fun pickLink(copied: String?, transcript: String): String? =
    copied ?: HTTPS_URL.findAll(transcript).lastOrNull()?.value?.trimEnd('.', ',', ')', ']', ';', ':')

/** El texto copiado, solo si es un único enlace https. */
internal fun asLink(text: String): String? = text.trim().takeIf { HTTPS_URL.matches(it) }

/** Claude Code puede pintar cortado el enlace de inicio de sesión. */
internal fun isCutLoginLink(url: String): Boolean = "/oauth/authorize" in url && "client_id=" !in url
