package com.dremarc.zafiro.memory

interface MemoryRepository {
    suspend fun all(): List<MemoryItem>
    suspend fun get(id: String): MemoryItem?
    suspend fun upsert(item: MemoryItem)
    suspend fun delete(id: String)
    suspend fun search(query: String, statuses: Set<MemoryStatus>, limit: Int): List<MemoryItem>
    suspend fun byRef(ref: String): List<MemoryItem>
}

object FtsQuery {
    fun terms(text: String, maxTerms: Int = 12): List<String> =
        TextNormalizer.tokens(text).distinct().take(maxTerms)

    fun build(text: String, maxTerms: Int = 12): String? =
        terms(text, maxTerms).takeIf { it.isNotEmpty() }?.joinToString(" OR ") { "$it*" }
}

class InMemoryMemoryRepository : MemoryRepository {
    private val items = LinkedHashMap<String, MemoryItem>()

    override suspend fun all(): List<MemoryItem> = items.values.toList()

    override suspend fun get(id: String): MemoryItem? = items[id]

    override suspend fun upsert(item: MemoryItem) {
        items[item.id] = item
    }

    override suspend fun delete(id: String) {
        items.remove(id)
    }

    override suspend fun search(query: String, statuses: Set<MemoryStatus>, limit: Int): List<MemoryItem> {
        val terms = FtsQuery.terms(query)
        if (terms.isEmpty()) return emptyList()
        return items.values
            .filter { it.status in statuses }
            .filter { item ->
                val words = TextNormalizer.normalize(item.text + " " + item.tags.joinToString(" ")).split(' ')
                terms.any { term -> words.any { it.startsWith(term) } }
            }
            .take(limit)
    }

    override suspend fun byRef(ref: String): List<MemoryItem> = items.values.filter { it.ref == ref }
}
