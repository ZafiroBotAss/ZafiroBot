package com.dremarc.zafiro.vault

data class VaultEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val modifiedAt: Long = 0,
    val size: Long = 0,
)

class VaultPathException(message: String) : IllegalArgumentException(message)

interface VaultAccess {
    suspend fun list(dir: String): List<VaultEntry>
    suspend fun readText(path: String): String?
    suspend fun writeText(path: String, text: String)
    suspend fun delete(path: String): Boolean
    suspend fun modifiedAt(path: String): Long?
}

object VaultPath {
    private val forbidden = Regex("[\\u0000-\\u001F\\\\]")

    fun normalize(path: String): String {
        val trimmed = path.trim()
        if (trimmed.startsWith("/")) throw VaultPathException("absolute path")
        if (forbidden.containsMatchIn(trimmed)) throw VaultPathException("invalid character")
        val parts = trimmed.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." || it.isBlank() }) throw VaultPathException("path escapes the folder")
        return parts.joinToString("/")
    }

    fun segments(path: String): List<String> = normalize(path).split('/').filter { it.isNotEmpty() }

    fun parent(path: String): String = normalize(path).substringBeforeLast('/', "")

    fun name(path: String): String = normalize(path).substringAfterLast('/')

    fun join(vararg parts: String): String = normalize(parts.filter { it.isNotEmpty() }.joinToString("/"))

    fun isUnder(path: String, root: String): Boolean {
        val p = normalize(path)
        val r = normalize(root)
        return p == r || p.startsWith("$r/")
    }

    fun safeFileName(raw: String, max: Int = 60): String {
        val cleaned = raw.replace(Regex("[\\u0000-\\u001F\\\\/:*?\"<>|#^\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(max)
            .trim()
        return cleaned.ifEmpty { "sin titulo" }
    }
}

object VaultLayout {
    const val OWNED = "Zafiro"
    const val LOCAL_NOTES = "Zafiro-Memoria"
    const val HISTORY = "Zafiro/Historial"
    const val MEMORY = "Zafiro/Memoria"
    const val PROPOSALS = "Zafiro/Propuestas"
    const val PENDING = "Zafiro/Pendientes.md"
}

suspend fun VaultAccess.markdownEntries(
    dir: String,
    max: Int,
    depth: Int = 0,
    skipDir: (String) -> Boolean = { false },
): List<VaultEntry> {
    if (depth > 6) return emptyList()
    val out = ArrayList<VaultEntry>()
    for (entry in list(dir)) {
        when {
            entry.name.startsWith(".") -> Unit
            entry.isDirectory -> if (!skipDir(entry.path)) out += markdownEntries(entry.path, max, depth + 1, skipDir)
            entry.name.endsWith(".md") -> out += entry
        }
        if (out.size >= max) break
    }
    return out.take(max)
}

class GuardedVault(private val inner: VaultAccess, private val owned: String = VaultLayout.OWNED) : VaultAccess {
    override suspend fun list(dir: String): List<VaultEntry> = inner.list(VaultPath.normalize(dir))

    override suspend fun readText(path: String): String? = inner.readText(VaultPath.normalize(path))

    override suspend fun modifiedAt(path: String): Long? = inner.modifiedAt(VaultPath.normalize(path))

    override suspend fun writeText(path: String, text: String) {
        val clean = ownedPath(path)
        inner.writeText(clean, text)
    }

    override suspend fun delete(path: String): Boolean = inner.delete(ownedPath(path))

    private fun ownedPath(path: String): String {
        val clean = VaultPath.normalize(path)
        if (clean == owned || !VaultPath.isUnder(clean, owned)) throw VaultPathException("outside the Zafiro folder")
        return clean
    }
}

class InMemoryVault(private val clock: () -> Long = System::currentTimeMillis) : VaultAccess {
    private val files = LinkedHashMap<String, Pair<String, Long>>()

    override suspend fun list(dir: String): List<VaultEntry> {
        val base = VaultPath.normalize(dir)
        val prefix = if (base.isEmpty()) "" else "$base/"
        val entries = LinkedHashMap<String, VaultEntry>()
        for ((path, value) in files) {
            if (!path.startsWith(prefix)) continue
            val rest = path.removePrefix(prefix)
            val head = rest.substringBefore('/')
            if ('/' in rest) {
                entries.putIfAbsent(head, VaultEntry(prefix + head, head, true))
            } else {
                entries[head] = VaultEntry(path, head, false, value.second, value.first.length.toLong())
            }
        }
        return entries.values.toList()
    }

    override suspend fun readText(path: String): String? = files[VaultPath.normalize(path)]?.first

    override suspend fun writeText(path: String, text: String) {
        val clean = VaultPath.normalize(path)
        if (clean.isEmpty()) throw VaultPathException("empty path")
        files[clean] = text to clock()
    }

    override suspend fun delete(path: String): Boolean = files.remove(VaultPath.normalize(path)) != null

    override suspend fun modifiedAt(path: String): Long? = files[VaultPath.normalize(path)]?.second
}
