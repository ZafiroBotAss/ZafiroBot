package com.dremarc.zafiro.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.dremarc.zafiro.vault.IndexedNote
import com.dremarc.zafiro.vault.NoteExcerpt
import com.dremarc.zafiro.vault.NoteIndex
import com.dremarc.zafiro.vault.NoteText

@Entity(tableName = "note")
data class NoteEntity(
    @PrimaryKey val path: String,
    val vault: String,
    val modifiedAt: Long,
    val size: Long,
    val hash: String,
)

@Entity(tableName = "note_chunk", indices = [Index("path")])
data class NoteChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val title: String,
    val text: String,
    val normalized: String,
)

@Fts4(contentEntity = NoteChunkEntity::class)
@Entity(tableName = "note_fts")
data class NoteFtsEntity(val normalized: String)

@Dao
interface NoteDao {
    @Query("SELECT * FROM note")
    suspend fun notes(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Insert
    suspend fun insert(chunks: List<NoteChunkEntity>)

    @Query("DELETE FROM note_chunk WHERE path = :path")
    suspend fun deleteChunks(path: String)

    @Query("DELETE FROM note WHERE path = :path")
    suspend fun deleteNote(path: String)

    @Query(
        "SELECT note_chunk.* FROM note_chunk JOIN note_fts ON note_chunk.id = note_fts.docid " +
            "WHERE note_fts MATCH :query LIMIT :limit",
    )
    suspend fun search(query: String, limit: Int): List<NoteChunkEntity>

    @Transaction
    suspend fun replace(note: NoteEntity, chunks: List<NoteChunkEntity>) {
        deleteChunks(note.path)
        upsert(note)
        insert(chunks)
    }

    @Transaction
    suspend fun remove(path: String) {
        deleteChunks(path)
        deleteNote(path)
    }
}

@Database(entities = [NoteEntity::class, NoteChunkEntity::class, NoteFtsEntity::class], version = 1, exportSchema = false)
abstract class NoteIndexDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao

    companion object {
        fun create(context: Context): NoteIndexDatabase =
            Room.databaseBuilder(context, NoteIndexDatabase::class.java, "note-index.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}

class RoomNoteIndex(database: NoteIndexDatabase) : NoteIndex {
    private val dao = database.noteDao()

    private fun IndexedNote.toEntity() = NoteEntity(path, vault, modifiedAt, size, hash)

    override suspend fun notes(): List<IndexedNote> =
        dao.notes().map { IndexedNote(it.path, it.vault, it.modifiedAt, it.size, it.hash) }

    override suspend fun put(note: IndexedNote, excerpts: List<NoteExcerpt>) = dao.replace(
        note.toEntity(),
        excerpts.map {
            NoteChunkEntity(path = note.path, title = it.title, text = it.text, normalized = NoteText.tokens(it).joinToString(" "))
        },
    )

    override suspend fun touch(note: IndexedNote) = dao.upsert(note.toEntity())

    override suspend fun remove(path: String) = dao.remove(path)

    override suspend fun search(match: String, limit: Int): List<NoteExcerpt> =
        dao.search(match, limit).map { NoteExcerpt(it.title, it.text) }
}
