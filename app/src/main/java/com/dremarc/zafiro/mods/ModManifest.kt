package com.dremarc.zafiro.mods

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

@Serializable
data class ModManifest(
    val schema: Int = 1,
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val author: String = "",
    val license: String = "",
    val notice: String = "",
    val derivedFrom: String = "",
    val minZafiro: String = "",
    val permissions: List<String> = emptyList(),
    val commands: List<ModCommand> = emptyList(),
    val plannerTools: List<PlannerTool> = emptyList(),
    val settings: List<ModSetting> = emptyList(),
    val i18n: Map<String, Map<String, String>> = emptyMap(),
    val entry: ModEntry = ModEntry(),
) {
    val parsedPermissions: List<ModPermission> get() = permissions.map(ModPermission::parse)

    companion object {
        const val SCHEMA = 1
        const val FILE_NAME = "mod.json"

        private val json = Json { ignoreUnknownKeys = false; isLenient = false }

        fun parse(text: String): Result<ModManifest> = runCatching { json.decodeFromString(serializer(), text) }
    }
}

@Serializable
data class ModCommand(
    val patterns: List<String>,
    @SerialName("do") val steps: List<ModStep>,
)

@Serializable
data class ModStep(
    val action: String,
    val args: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class PlannerTool(
    val name: String,
    val description: String,
    val args: Map<String, String> = emptyMap(),
    @SerialName("do") val steps: List<ModStep> = emptyList(),
)

@Serializable
data class ModSetting(
    val key: String,
    val label: String,
    val type: String = "string",
    val default: String = "",
)

@Serializable
data class ModEntry(
    val type: String = ENTRY_BUILTIN,
    val url: String = "",
) {
    companion object {
        const val ENTRY_BUILTIN = "builtin"
        const val ENTRY_MCP = "mcp"
    }
}

data class ModPermission(val name: String, val optional: Boolean) {
    val raw: String get() = if (optional) "$name?" else name

    companion object {
        fun parse(raw: String): ModPermission {
            val trimmed = raw.trim()
            return if (trimmed.endsWith("?")) ModPermission(trimmed.dropLast(1), true) else ModPermission(trimmed, false)
        }
    }
}
