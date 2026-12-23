package com.dremarc.zafiro.phonecontext

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Qué datos del teléfono puede ver la IA. Lo delicado viene apagado. */
@Serializable
data class ContextSettings(
    val tasks: Boolean = true,
    val reminders: Boolean = true,
    val dateTime: Boolean = true,
    val battery: Boolean = true,
    val calendar: Boolean = false,
    val notifications: Boolean = false,
    val memory: Boolean = false,
)

interface ContextSettingsStore {
    fun load(): ContextSettings
    fun save(settings: ContextSettings)
}

class FileContextSettingsStore(private val file: File) : ContextSettingsStore {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    override fun load(): ContextSettings =
        runCatching { if (file.isFile) json.decodeFromString<ContextSettings>(file.readText()) else null }
            .getOrNull() ?: ContextSettings()

    @Synchronized
    override fun save(settings: ContextSettings) {
        file.absoluteFile.parentFile?.mkdirs()
        file.writeText(json.encodeToString(settings))
    }
}

class LocalOnlyContextSettings(private val base: ContextSettingsStore) : ContextSettingsStore {
    override fun load(): ContextSettings = base.load().copy(tasks = true, reminders = true, dateTime = true, calendar = true)
    override fun save(settings: ContextSettings) = base.save(settings)
}
