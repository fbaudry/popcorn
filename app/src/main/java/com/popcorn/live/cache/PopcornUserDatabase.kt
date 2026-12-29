package com.popcorn.live.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoriteEntity::class,
        PlaybackProgressEntity::class,
        LastPlaybackEntity::class,
        WatchedEpisodeEntity::class,
    ],
    version = PopcornUserDatabase.VERSION,
    exportSchema = true,
)
abstract class PopcornUserDatabase : RoomDatabase() {
    abstract fun userLibraryDao(): UserLibraryDao
    abstract fun legacyHistorySplitDao(): LegacyHistorySplitDao

    companion object {
        internal const val VERSION = 4
        internal val migrations get() = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watched_episodes` " +
                        "(`episodeId` TEXT NOT NULL, `seriesId` TEXT NOT NULL, " +
                        "`watchedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`episodeId`))",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE favorites_v3 (
                        profileId TEXT NOT NULL, kind TEXT NOT NULL, itemId TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL, PRIMARY KEY (profileId, kind, itemId)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO favorites_v3 (profileId, kind, itemId, createdAtMillis)
                    SELECT 'legacy', kind, itemId, createdAtMillis FROM favorites
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE favorites")
                db.execSQL("ALTER TABLE favorites_v3 RENAME TO favorites")

                db.execSQL(
                    """
                    CREATE TABLE playback_progress_v3 (
                        profileId TEXT NOT NULL, kind TEXT NOT NULL, itemId TEXT NOT NULL,
                        parentId TEXT, title TEXT NOT NULL, imageUrl TEXT, containerExtension TEXT,
                        positionMillis INTEGER NOT NULL, durationMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL, PRIMARY KEY (profileId, kind, itemId)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO playback_progress_v3 (
                        profileId, kind, itemId, parentId, title, imageUrl, containerExtension,
                        positionMillis, durationMillis, updatedAtMillis
                    )
                    SELECT 'legacy', kind, itemId, parentId, title, imageUrl, containerExtension,
                        positionMillis, durationMillis, updatedAtMillis FROM playback_progress
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE playback_progress")
                db.execSQL("ALTER TABLE playback_progress_v3 RENAME TO playback_progress")

                db.execSQL(
                    """
                    CREATE TABLE last_playback_v3 (
                        profileId TEXT NOT NULL, kind TEXT NOT NULL, itemId TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL, PRIMARY KEY (profileId, kind)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO last_playback_v3 (profileId, kind, itemId, updatedAtMillis)
                    SELECT 'legacy', kind, itemId, updatedAtMillis FROM last_playback
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE last_playback")
                db.execSQL("ALTER TABLE last_playback_v3 RENAME TO last_playback")

                db.execSQL(
                    """
                    CREATE TABLE watched_episodes_v3 (
                        profileId TEXT NOT NULL, episodeId TEXT NOT NULL, seriesId TEXT NOT NULL,
                        watchedAtMillis INTEGER NOT NULL, PRIMARY KEY (profileId, episodeId)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO watched_episodes_v3 (profileId, episodeId, seriesId, watchedAtMillis)
                    SELECT 'legacy', episodeId, seriesId, watchedAtMillis FROM watched_episodes
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE watched_episodes")
                db.execSQL("ALTER TABLE watched_episodes_v3 RENAME TO watched_episodes")
            }
        }

        // The per-profile series query reads existing watched episodes. No schema or row changes.
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        fun create(context: Context, suffix: String = ""): PopcornUserDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                PopcornUserDatabase::class.java,
                "popcorn-user$suffix.db",
            ).addMigrations(*migrations).build()
    }
}
