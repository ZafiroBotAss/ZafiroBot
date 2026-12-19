package com.dremarc.zafiro.agent

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private val agentJson = Json { ignoreUnknownKeys = true }

class FileLedgerStore(private val file: File) : LedgerStore {
    private val items = LinkedHashMap<String, LedgerEntry>()

    init {
        val loaded = runCatching {
            if (file.isFile) agentJson.decodeFromString<List<LedgerEntry>>(file.readText()) else emptyList()
        }.getOrDefault(emptyList())
        loaded.forEach { items[it.fingerprint] = it }
    }

    @Synchronized
    override fun get(fingerprint: String): LedgerEntry? = items[fingerprint]

    @Synchronized
    override fun put(entry: LedgerEntry) {
        items[entry.fingerprint] = entry
        persist()
    }

    @Synchronized
    override fun remove(fingerprint: String) {
        if (items.remove(fingerprint) != null) persist()
    }

    @Synchronized
    override fun all(): List<LedgerEntry> = items.values.toList()

    private fun persist() {
        file.absoluteFile.parentFile?.mkdirs()
        val temp = File(file.absolutePath + ".tmp")
        temp.writeText(agentJson.encodeToString(items.values.toList()))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

class FileAuditLog(private val file: File) : AuditLog {
    @Synchronized
    override fun append(entry: AuditEntry) {
        file.absoluteFile.parentFile?.mkdirs()
        file.appendText(agentJson.encodeToString(entry) + "\n")
    }

    @Synchronized
    override fun entries(): List<AuditEntry> {
        if (!file.isFile) return emptyList()
        return file.readLines().mapNotNull { line ->
            if (line.isBlank()) null else runCatching { agentJson.decodeFromString<AuditEntry>(line) }.getOrNull()
        }
    }
}
