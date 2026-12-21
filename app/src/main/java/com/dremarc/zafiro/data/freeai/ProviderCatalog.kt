package com.dremarc.zafiro.data.freeai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Un proveedor del catálogo recortado de models.dev. */
data class CatalogProvider(
    val id: String,
    val name: String,
    val url: String,
    val models: List<String>,
)

/** `assets/ai_catalog.json`, generado por `scripts/generar_catalogo_ia.py`. */
object ProviderCatalog {
    const val ASSET = "ai_catalog.json"

    /** Las entradas cuya URL no pase la misma validación que una escrita a mano se descartan. */
    fun parse(text: String): List<CatalogProvider> {
        val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return emptyList()
        val items = root["providers"] as? JsonArray ?: return emptyList()
        return items.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            fun text(key: String) = (o[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val url = normalizeBaseUrl(text("url")) ?: return@mapNotNull null
            val name = cleanProviderName(text("name")) ?: return@mapNotNull null
            val models = (o["models"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            CatalogProvider(text("id"), name, url, models)
        }
    }

    fun search(catalog: List<CatalogProvider>, query: String): List<CatalogProvider> {
        val q = query.trim()
        if (q.isEmpty()) return catalog
        return catalog.filter { it.name.contains(q, ignoreCase = true) || it.id.contains(q, ignoreCase = true) }
    }
}
