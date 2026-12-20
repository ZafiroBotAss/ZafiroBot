package com.dremarc.zafiro.data.local

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "memory", indices = [Index("status"), Index("ref")])
data class MemoryEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val text: String,
    val normalized: String,
    val tags: String,
    val source: String,
    val importance: Int,
    val createdAt: Long,
    val lastUsedAt: Long,
    val useCount: Int,
    val pinned: Boolean,
    val status: String,
    val supersededBy: String?,
    val ref: String,
)

@Fts4(contentEntity = MemoryEntity::class)
@Entity(tableName = "memory_fts")
data class MemoryFtsEntity(
    val normalized: String,
    val tags: String,
)
