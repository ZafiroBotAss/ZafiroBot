package com.dremarc.zafiro.vault

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

interface PendingStateStore {
    fun load(): Map<String, TaskFields>
    fun save(snapshots: Map<String, TaskFields>)
}

class InMemoryPendingStateStore : PendingStateStore {
    private var data: Map<String, TaskFields> = emptyMap()

    @Synchronized
    override fun load(): Map<String, TaskFields> = data

    @Synchronized
    override fun save(snapshots: Map<String, TaskFields>) {
        data = snapshots.toMap()
    }
}

class FilePendingStateStore(private val file: File) : PendingStateStore {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    override fun load(): Map<String, TaskFields> =
        runCatching { if (file.isFile) json.decodeFromString<Map<String, TaskFields>>(file.readText()) else null }
            .getOrNull() ?: emptyMap()

    @Synchronized
    override fun save(snapshots: Map<String, TaskFields>) {
        file.absoluteFile.parentFile?.mkdirs()
        file.writeText(json.encodeToString(snapshots))
    }
}
