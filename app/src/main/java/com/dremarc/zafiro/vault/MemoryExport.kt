package com.dremarc.zafiro.vault

import com.dremarc.zafiro.memory.MemoryItem
import com.dremarc.zafiro.memory.MemorySource
import com.dremarc.zafiro.memory.MemoryStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object MemoryExport {
    private const val INDEX = "Índice"

    fun exportable(items: List<MemoryItem>): List<MemoryItem> =
        items.filter { it.status == MemoryStatus.ACTIVE && it.source != MemorySource.OBSIDIAN }

    fun noteName(item: MemoryItem): String {
        val head = VaultPath.safeFileName(item.text.take(40), 40)
        return "$head (${ConversationNote.shortId(item.id)})"
    }

    fun render(item: MemoryItem, all: List<MemoryItem>, zone: ZoneId): String {
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd").format(Instant.ofEpochMilli(item.createdAt).atZone(zone))
        val related = all.filter { other -> other.id != item.id && other.tags.any { it in item.tags } }.take(5)
        return buildString {
            append("---\ntags: [zafiro, memoria, ${item.kind.name.lowercase()}]\n")
            append("origen: ${item.source.name.lowercase()}\nfecha: $date\nfijada: ${item.pinned}\nid: ${item.id}\n---\n")
            append(item.text.trim()).append("\n\n")
            if (item.tags.isNotEmpty()) append("Etiquetas: ").append(item.tags.joinToString(" ") { "#$it" }).append("\n\n")
            if (related.isNotEmpty()) {
                append("Relacionadas: ").append(related.joinToString(", ") { "[[${noteName(it)}]]" }).append("\n\n")
            }
            append("Volver: [[${VaultLayout.MEMORY}/$INDEX|$INDEX]]\n")
        }
    }

    fun renderIndex(items: List<MemoryItem>): String = buildString {
        append("---\ntags: [zafiro, memoria]\n---\n# Memoria de Zafiro\n")
        items.groupBy { it.kind }.toSortedMap().forEach { (kind, group) ->
            append("\n## ${kind.name.lowercase().replaceFirstChar { it.uppercase() }}\n\n")
            group.sortedBy { it.createdAt }.forEach { append("- [[${noteName(it)}]]\n") }
        }
    }

    suspend fun export(vault: VaultAccess, writer: VaultWriter, items: List<MemoryItem>, zone: ZoneId): Int {
        val list = exportable(items)
        val wanted = list.associateBy { "${noteName(it)}.md" }
        var written = 0
        for ((file, item) in wanted) {
            if (writer.writeIfChanged("${VaultLayout.MEMORY}/$file", render(item, list, zone))) written++
        }
        if (writer.writeIfChanged("${VaultLayout.MEMORY}/$INDEX.md", renderIndex(list))) written++
        for (entry in vault.list(VaultLayout.MEMORY)) {
            if (!entry.isDirectory && entry.name.endsWith(".md") && entry.name != "$INDEX.md" && entry.name !in wanted) {
                writer.remove(entry.path)
            }
        }
        return written
    }
}
