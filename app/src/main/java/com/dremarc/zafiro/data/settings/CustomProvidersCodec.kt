package com.dremarc.zafiro.data.settings

import com.dremarc.zafiro.domain.model.CustomProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** IA añadidas como JSON, para guardarlas en las preferencias cifradas junto a las demás claves. */
internal object CustomProvidersCodec {
    fun encode(providers: List<CustomProvider>): String = buildJsonArray {
        providers.forEach { p ->
            add(
                buildJsonObject {
                    put("uid", p.uid)
                    put("name", p.label)
                    put("url", p.url)
                    put("model", p.model)
                    put("key", p.apiKey.trim())
                    put("auto", p.auto)
                },
            )
        }
    }.toString()

    /** Ignora las entradas incompletas; nada guardado o ilegible: lista vacía. */
    fun decode(stored: String?): List<CustomProvider> {
        val items = stored?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() } as? JsonArray
            ?: return emptyList()
        return items.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            fun text(key: String) = (o[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val provider = CustomProvider(
                uid = text("uid"),
                label = text("name"),
                url = text("url"),
                model = text("model"),
                apiKey = text("key"),
                auto = (o["auto"] as? JsonPrimitive)?.booleanOrNull ?: false,
            )
            provider.takeIf { it.uid.isNotBlank() && it.label.isNotBlank() && it.url.isNotBlank() }
        }
    }
}
