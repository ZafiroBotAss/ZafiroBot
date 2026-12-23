package com.dremarc.zafiro.vault

import com.dremarc.zafiro.agent.Fingerprint
import com.dremarc.zafiro.memory.MemoryKind
import com.dremarc.zafiro.memory.MemoryRepository
import com.dremarc.zafiro.memory.MemoryService
import com.dremarc.zafiro.memory.MemorySource

object NoteChunker {
    private val frontmatter = Regex("(?s)\\A---\\r?\\n.*?\\r?\\n---\\r?\\n?")

    fun chunk(text: String, maxChars: Int = 400, minChars: Int = 12): List<String> {
        val body = frontmatter.replaceFirst(text, "")
        val result = ArrayList<String>()
        for (block in body.split(Regex("\\n\\s*\\n"))) {
            val clean = block.replace(Regex("\\s+"), " ").trim()
            if (clean.length < minChars) continue
            var rest = clean
            while (rest.length > maxChars) {
                val cut = rest.lastIndexOf(' ', maxChars).takeIf { it > maxChars / 2 } ?: maxChars
                result += rest.take(cut).trim()
                rest = rest.drop(cut).trim()
            }
            if (rest.length >= minChars) result += rest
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
        for (file in vault.markdownEntries(root, maxFiles).map { it.path }) {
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
}
