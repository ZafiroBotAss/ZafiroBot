package com.dremarc.zafiro.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory")
    suspend fun all(): List<MemoryEntity>

    @Query("SELECT * FROM memory WHERE id = :id")
    suspend fun get(id: String): MemoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: MemoryEntity)

    @Update
    suspend fun update(entity: MemoryEntity): Int

    @Query("DELETE FROM memory WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM memory WHERE ref = :ref")
    suspend fun byRef(ref: String): List<MemoryEntity>

    @Query(
        "SELECT memory.* FROM memory JOIN memory_fts ON memory.rowid = memory_fts.docid " +
            "WHERE memory_fts MATCH :query AND memory.status IN (:statuses) LIMIT :limit",
    )
    suspend fun search(query: String, statuses: List<String>, limit: Int): List<MemoryEntity>
}
