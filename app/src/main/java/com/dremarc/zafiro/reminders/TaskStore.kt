package com.dremarc.zafiro.reminders

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface TaskStore {
    fun all(): List<PendingTask>
    fun get(id: String): PendingTask?
    fun put(task: PendingTask)
    fun remove(id: String)
    fun update(id: String, change: (PendingTask) -> PendingTask): PendingTask?
}

class InMemoryTaskStore : TaskStore {
    private val items = LinkedHashMap<String, PendingTask>()

    @Synchronized
    override fun all(): List<PendingTask> = items.values.toList()

    @Synchronized
    override fun get(id: String): PendingTask? = items[id]

    @Synchronized
    override fun put(task: PendingTask) {
        items[task.id] = task
    }

    @Synchronized
    override fun remove(id: String) {
        items.remove(id)
    }

    @Synchronized
    override fun update(id: String, change: (PendingTask) -> PendingTask): PendingTask? {
        val current = items[id] ?: return null
        return change(current).also { items[id] = it }
    }
}

class FileTaskStore(private val file: File) : TaskStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val items = LinkedHashMap<String, PendingTask>()

    init {
        val loaded = runCatching {
            if (file.isFile) json.decodeFromString<List<PendingTask>>(file.readText()) else emptyList()
        }.getOrDefault(emptyList())
        loaded.forEach { items[it.id] = it }
    }

    @Synchronized
    override fun all(): List<PendingTask> = items.values.toList()

    @Synchronized
    override fun get(id: String): PendingTask? = items[id]

    @Synchronized
    override fun put(task: PendingTask) {
        items[task.id] = task
        persist()
    }

    @Synchronized
    override fun remove(id: String) {
        if (items.remove(id) != null) persist()
    }

    @Synchronized
    override fun update(id: String, change: (PendingTask) -> PendingTask): PendingTask? {
        val current = items[id] ?: return null
        val next = change(current)
        items[id] = next
        persist()
        return next
    }

    private fun persist() {
        file.absoluteFile.parentFile?.mkdirs()
        val temp = File(file.absolutePath + ".tmp")
        temp.writeText(json.encodeToString(items.values.toList()))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}
