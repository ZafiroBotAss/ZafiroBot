package com.dremarc.zafiro.memory

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class MemorySettings(
    val enabled: Boolean = true,
    val vaultUri: String = "",
    val readNotes: Boolean = false,
    val notesFolder: String = "",
    val noteMemory: Boolean = true,
    val excludedFolders: List<String> = emptyList(),
) {
    val vaultConfigured: Boolean get() = vaultUri.isNotBlank()
}

interface MemorySettingsStore {
    fun load(): MemorySettings
    fun save(settings: MemorySettings)
}

fun MemorySettingsStore.update(change: (MemorySettings) -> MemorySettings): MemorySettings =
    change(load()).also(::save)

class InMemoryMemorySettingsStore(private var settings: MemorySettings = MemorySettings()) : MemorySettingsStore {
    @Synchronized
    override fun load(): MemorySettings = settings

    @Synchronized
    override fun save(settings: MemorySettings) {
        this.settings = settings
    }
}

class FileMemorySettingsStore(private val file: File) : MemorySettingsStore {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    override fun load(): MemorySettings =
        runCatching { if (file.isFile) json.decodeFromString<MemorySettings>(file.readText()) else null }
            .getOrNull() ?: MemorySettings()

    @Synchronized
    override fun save(settings: MemorySettings) {
        file.absoluteFile.parentFile?.mkdirs()
        file.writeText(json.encodeToString(settings))
    }
}
