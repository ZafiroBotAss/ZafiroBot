package com.dremarc.zafiro.vault

import com.dremarc.zafiro.agent.Fingerprint
import com.dremarc.zafiro.memory.MemoryKind
import com.dremarc.zafiro.memory.MemoryRepository
import com.dremarc.zafiro.memory.MemoryService
import com.dremarc.zafiro.memory.MemorySource

object NoteChunker {
    private val frontmatter = Regex("(?s)\\A---\\r?\\n.*?\\r?\\n---\\r?\\n?")

    fun chunk(text: String, maxChars: Int = 400): List<String> {
        val body = frontmatter.replaceFirst(text, "")
        val result = ArrayList<String>()
        for (block in body.split(Regex("\\n\\s*\\n"))) {
            val clean = block.replace(Regex("\\s+"), " ").trim()
            if (clean.length < 12) continue
            var rest = clean
            while (rest.length > maxChars) {
                val cut = rest.lastIndexOf(' ', maxChars).takeIf { it > maxChars / 2 } ?: maxChars
                result += rest.take(cut).trim()
                rest = rest.drop(cut).trim()
            }
            if (rest.length >= 12) result += rest
        }
        return result
    }
}

class NoteIndexer(
    private val vault: VaultAccess,
    private val memory: MemoryService,
    private val repository: MemoryRepository,
    private val maxFiles: Int = 200,
    private val maxChunks: Int = 300,
    private val maxFileChars: Int = 100_000,
) {
    suspend fun index(folder: String): Int {
        val root = VaultPath.normalize(folder)
        if (root.isEmpty() || VaultPath.isUnder(root, VaultLayout.OWNED) || root.startsWith(".")) return 0
        var added = 0
        var chunks = 0
        for (file in markdownFiles(root).take(maxFiles)) {
            val text = vault.readText(file)?.take(maxFileChars) ?: continue
            for (piece in NoteChunker.chunk(text)) {
                if (chunks++ >= maxChunks) return added
                val ref = "note:$file#${Fingerprint.sha256(piece).take(16)}"
                if (repository.byRef(ref).isNotEmpty()) continue
                memory.remember(
                    piece,
                    MemorySource.OBSIDIAN,
                    MemoryKind.SEMANTIC,
                    tags = listOf("obsidian"),
                    importance = 30,
                    ref = ref,
                )
                added++
            }
        }
        return added
    }

    private suspend fun markdownFiles(dir: String, depth: Int = 0): List<String> {
        if (depth > 4) return emptyList()
        val out = ArrayList<String>()
        for (entry in vault.list(dir)) {
            when {
                entry.name.startsWith(".") -> Unit
                entry.isDirectory -> out += markdownFiles(entry.path, depth + 1)
                entry.name.endsWith(".md") -> out += entry.path
            }
            if (out.size >= maxFiles) break
        }
        return out
    }
}
