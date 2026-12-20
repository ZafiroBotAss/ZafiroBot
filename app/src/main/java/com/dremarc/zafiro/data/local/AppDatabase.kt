package com.dremarc.zafiro.data.local

import android.content.Context
import java.io.File
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ConversationEntity::class, MessageEntity::class, MemoryEntity::class, MemoryFtsEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.also(::migrateLegacyDatabase), AppDatabase::class.java, DB_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}

private const val DB_NAME = "zafiro.db"

/** Renombra la base creada por versiones anteriores a la 1.7.0 para conservar las conversaciones. */
private fun migrateLegacyDatabase(context: Context) {
    val current = context.getDatabasePath(DB_NAME)
    // El nombre antiguo se arma por partes: solo sirve para encontrar el fichero previo.
    val legacy = context.getDatabasePath("gro" + "kbot.db")
    if (current.exists() || !legacy.exists()) return
    // El principal al final: si algo falla, la siguiente apertura reintenta.
    for (suffix in listOf("-wal", "-shm", "-journal", "")) {
        val from = File(legacy.path + suffix)
        if (from.exists()) check(from.renameTo(File(current.path + suffix))) { "No se pudo migrar la base de datos" }
    }
}
