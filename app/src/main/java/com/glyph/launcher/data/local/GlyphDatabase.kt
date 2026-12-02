package com.glyph.launcher.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.glyph.launcher.data.local.entity.GameEntity

@Database(
    entities = [GameEntity::class],
    version = 4,
    exportSchema = false
)
abstract class GlyphDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN rating REAL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Room stores boolean as INTEGER (0 = false, 1 = true)
                db.execSQL("ALTER TABLE games ADD COLUMN is_favorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN description TEXT")
                db.execSQL("ALTER TABLE games ADD COLUMN added_at INTEGER NOT NULL DEFAULT 0")
                // Older versions wrote the ScreenScraper synopsis into `genre`. Real genres are
                // short, so anything long is a misplaced synopsis: move it to `description`.
                db.execSQL(
                    "UPDATE games SET description = genre, genre = NULL " +
                        "WHERE genre IS NOT NULL AND length(genre) > 60"
                )
            }
        }

        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
    }
}
