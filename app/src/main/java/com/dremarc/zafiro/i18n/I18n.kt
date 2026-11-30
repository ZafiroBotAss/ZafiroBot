package com.dremarc.zafiro.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Idioma activo. La clave de cada texto es el propio texto en español: si el paquete
 * descargado no lo trae, se muestra en español.
 */
object I18n {
    const val BASE = "es"

    // Estado de Compose: al cambiar de idioma las pantallas se redibujan solas.
    var language: String by mutableStateOf(BASE)
        private set
    private var table: Map<String, String> by mutableStateOf(emptyMap())

    fun use(code: String, translations: Map<String, String>) {
        table = translations
        language = code
    }

    internal fun translate(text: String): String = table[text]?.takeIf { it.isNotBlank() } ?: text
}

private val PLACEHOLDER = Regex("""\{(\d+)\}""")

/** Traduce [text] y sustituye `{0}`, `{1}`… por [args] en una sola pasada. */
fun tr(text: String, vararg args: Any?): String {
    val translated = I18n.translate(text)
    if (args.isEmpty()) return translated
    return PLACEHOLDER.replace(translated) { match ->
        val index = match.groupValues[1].toInt()
        if (index < args.size) args[index].toString() else match.value
    }
}
