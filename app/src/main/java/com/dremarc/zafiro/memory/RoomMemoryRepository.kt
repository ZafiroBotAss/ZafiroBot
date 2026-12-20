package com.dremarc.zafiro.memory

import androidx.room.withTransaction
import com.dremarc.zafiro.data.local.AppDatabase
import com.dremarc.zafiro.data.local.MemoryEntity

class RoomMemoryRepository(private val database: AppDatabase) : MemoryRepository {
    private val dao = database.memoryDao()

    override suspend fun all(): List<MemoryItem> = dao.all().map { it.toItem() }

    override suspend fun get(id: String): MemoryItem? = dao.get(id)?.toItem()

    override suspend fun upsert(item: MemoryItem) {
        database.withTransaction {
            val entity = item.toEntity()
            if (dao.update(entity) == 0) dao.insert(entity)
        }
    }

    override suspend fun delete(id: String) = dao.delete(id)

    override suspend fun search(query: String, statuses: Set<MemoryStatus>, limit: Int): List<MemoryItem> {
        val match = FtsQuery.build(query) ?: return emptyList()
        return dao.search(match, statuses.map { it.name }, limit).map { it.toItem() }
    }

    override suspend fun byRef(ref: String): List<MemoryItem> = dao.byRef(ref).map { it.toItem() }

    private fun MemoryEntity.toItem(): MemoryItem = MemoryItem(
        id = id,
        kind = MemoryKind.valueOf(kind),
        text = text,
        tags = tags.split(TAG_SEPARATOR).filter { it.isNotEmpty() },
        source = MemorySource.valueOf(source),
        importance = importance,
        createdAt = createdAt,
        lastUsedAt = lastUsedAt,
        useCount = useCount,
        pinned = pinned,
        status = MemoryStatus.valueOf(status),
        supersededBy = supersededBy,
        ref = ref,
    )

    private fun MemoryItem.toEntity(): MemoryEntity = MemoryEntity(
        id = id,
        kind = kind.name,
        text = text,
        normalized = TextNormalizer.normalize(text),
        tags = tags.joinToString(TAG_SEPARATOR),
        source = source.name,
        importance = importance,
        createdAt = createdAt,
        lastUsedAt = lastUsedAt,
        useCount = useCount,
        pinned = pinned,
        status = status.name,
        supersededBy = supersededBy,
        ref = ref,
    )

    private companion object {
        const val TAG_SEPARATOR = " "
    }
}
