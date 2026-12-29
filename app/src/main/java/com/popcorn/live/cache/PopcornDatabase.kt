package com.popcorn.live.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LiveCategoryEntity::class,
        LiveChannelEntity::class,
        CatalogMetadataEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class PopcornDatabase : RoomDatabase() {
    abstract fun liveCatalogDao(): LiveCatalogDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE live_channels ADD COLUMN popcornCategory TEXT")
                db.execSQL("ALTER TABLE live_channels ADD COLUMN popcornLanguage TEXT")
                db.execSQL("ALTER TABLE live_channels ADD COLUMN sectionHeader INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE catalog_metadata ADD COLUMN classificationVersion INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context, suffix: String = ""): PopcornDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                PopcornDatabase::class.java,
                "popcorn$suffix.db",
            ).addMigrations(MIGRATION_1_2).build()
    }
}
