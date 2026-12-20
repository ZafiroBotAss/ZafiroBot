package com.dremarc.zafiro.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                "`normalized` TEXT NOT NULL, `tags` TEXT NOT NULL, `source` TEXT NOT NULL, `importance` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, `useCount` INTEGER NOT NULL, " +
                "`pinned` INTEGER NOT NULL, `status` TEXT NOT NULL, `supersededBy` TEXT, `ref` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_status` ON `memory` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_ref` ON `memory` (`ref`)")
        db.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS `memory_fts` USING FTS4(`normalized` TEXT NOT NULL, `tags` TEXT NOT NULL, content=`memory`)",
        )
        db.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_fts_BEFORE_UPDATE BEFORE UPDATE ON `memory` " +
                "BEGIN DELETE FROM `memory_fts` WHERE `docid`=OLD.`rowid`; END",
        )
        db.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_fts_BEFORE_DELETE BEFORE DELETE ON `memory` " +
                "BEGIN DELETE FROM `memory_fts` WHERE `docid`=OLD.`rowid`; END",
        )
        db.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_fts_AFTER_UPDATE AFTER UPDATE ON `memory` " +
                "BEGIN INSERT INTO `memory_fts`(`docid`, `normalized`, `tags`) VALUES (NEW.`rowid`, NEW.`normalized`, NEW.`tags`); END",
        )
        db.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_fts_AFTER_INSERT AFTER INSERT ON `memory` " +
                "BEGIN INSERT INTO `memory_fts`(`docid`, `normalized`, `tags`) VALUES (NEW.`rowid`, NEW.`normalized`, NEW.`tags`); END",
        )
    }
}
