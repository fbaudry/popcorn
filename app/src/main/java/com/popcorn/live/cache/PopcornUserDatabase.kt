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
    version = 2,
    exportSchema = true,
)
abstract class PopcornUserDatabase : RoomDatabase() {
    abstract fun userLibraryDao(): UserLibraryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watched_episodes` " +
                        "(`episodeId` TEXT NOT NULL, `seriesId` TEXT NOT NULL, " +
                        "`watchedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`episodeId`))",
                )
            }
        }

        fun create(context: Context): PopcornUserDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                PopcornUserDatabase::class.java,
                "popcorn-user.db",
            ).addMigrations(MIGRATION_1_2).build()
    }
}
