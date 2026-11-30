package com.dremarc.zafiro.i18n

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Language(val code: String, val name: String)

private val CODE = Regex("""[a-z]{2,3}(-[A-Z]{2})?""")

/** El código se usa en rutas y URL: solo se aceptan formas como `en` o `pt-BR`. */
internal fun isLanguageCode(code: String): Boolean = CODE.matches(code)

internal fun parseIndex(text: String): List<Language> =
    Json.decodeFromString<List<Language>>(text).filter { isLanguageCode(it.code) && it.name.isNotBlank() }

internal fun parsePack(text: String): Map<String, String> =
    Json.decodeFromString<Map<String, String>>(text).also { require(it.isNotEmpty()) { "paquete vacío" } }
