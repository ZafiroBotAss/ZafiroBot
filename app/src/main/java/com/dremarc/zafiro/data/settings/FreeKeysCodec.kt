package com.dremarc.zafiro.data.settings

/** Guarda varias claves en un solo texto cifrado, separadas por salto de línea (una clave nunca lo lleva). */
internal object FreeKeysCodec {
    fun encode(keys: List<String>): String =
        keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

    /** Un valor antiguo con una sola clave da una lista de un elemento. */
    fun decode(raw: String?): List<String> =
        raw.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }
}
