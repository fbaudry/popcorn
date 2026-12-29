package com.popcorn.live.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MediaCategoryEntity::class,
        MediaItemEntity::class,
        MediaMetadataEntity::class,
        ProgrammeTitleEntity::class,
        SeriesIndexEntity::class,
        MovieIndexEntity::class,
        MovieLanguageEntity::class,
        MovieWordKeyEntity::class,
        MovieWordItemEntity::class,
    ],
    version = PopcornMediaDatabase.VERSION,
    exportSchema = true,
)
abstract class PopcornMediaDatabase : RoomDatabase() {
    abstract fun mediaCatalogDao(): MediaCatalogDao
    abstract fun mediaBrowseDao(): MediaBrowseDao
    internal abstract fun movieIndexDao(): MovieIndexDao

    companion object {
        internal const val VERSION = 6
        internal val migrations get() = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_metadata ADD COLUMN revision INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE media_metadata ADD COLUMN indexReady INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """CREATE TABLE movie_index (
                        id INTEGER NOT NULL PRIMARY KEY, position INTEGER NOT NULL,
                        categoryId TEXT NOT NULL, normalizedTitle TEXT NOT NULL,
                        groupId INTEGER, editionRank INTEGER
                    )""",
                )
                db.execSQL("CREATE UNIQUE INDEX index_movie_index_position ON movie_index(position)")
                db.execSQL("CREATE INDEX index_movie_index_categoryId_position ON movie_index(categoryId, position)")
                db.execSQL("CREATE INDEX index_movie_index_groupId_position ON movie_index(groupId, position)")
                db.execSQL("CREATE TABLE movie_languages (id INTEGER NOT NULL, code TEXT NOT NULL, PRIMARY KEY(id, code))")
                db.execSQL("CREATE INDEX index_movie_languages_code_id ON movie_languages(code, id)")
                db.execSQL("CREATE TABLE movie_word_keys (prefixKey INTEGER NOT NULL, word TEXT NOT NULL, PRIMARY KEY(prefixKey, word))")
                db.execSQL("CREATE TABLE movie_word_items (word TEXT NOT NULL, id INTEGER NOT NULL, PRIMARY KEY(word, id))")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_metadata ADD COLUMN programmeTitlesReady INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """CREATE TABLE programme_titles (
                        kind TEXT NOT NULL, title TEXT NOT NULL, id INTEGER NOT NULL,
                        PRIMARY KEY(kind, title, id)
                    )""",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Older Fire OS SQLite versions cannot rename a column. Only copy the two metadata rows.
                db.execSQL(
                    """CREATE TABLE media_metadata_new (
                        kind TEXT NOT NULL PRIMARY KEY, lastSuccessfulRefreshAt INTEGER, lastRefreshError TEXT,
                        revision INTEGER NOT NULL DEFAULT 0, movieIndexFormat INTEGER NOT NULL DEFAULT 0,
                        programmeTitlesFormat INTEGER NOT NULL DEFAULT 0
                    )""",
                )
                // v2 and v3 wrote movie format 1. Only v3 wrote programme format 1.
                // These historical values must stay fixed when the current formats advance.
                db.execSQL(
                    """INSERT INTO media_metadata_new
                        SELECT kind, lastSuccessfulRefreshAt, lastRefreshError, revision,
                            CASE WHEN kind = 'movies' AND indexReady = 1 AND lastSuccessfulRefreshAt IS NOT NULL
                                THEN 1 ELSE 0 END,
                            CASE WHEN programmeTitlesReady = 1 AND lastSuccessfulRefreshAt IS NOT NULL
                                THEN 1 ELSE 0 END
                        FROM media_metadata""",
                )
                db.execSQL("DROP TABLE media_metadata")
                db.execSQL("ALTER TABLE media_metadata_new RENAME TO media_metadata")
            }
        }

        // Genre projections read existing media columns. No schema or row changes.
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE series_index (
                        position INTEGER NOT NULL PRIMARY KEY, categoryId TEXT NOT NULL, id INTEGER NOT NULL
                    )""",
                )
                db.insertSeriesIndex()
                db.execSQL("CREATE INDEX index_series_index_categoryId_position ON series_index(categoryId, position)")
                db.execSQL("CREATE UNIQUE INDEX index_series_index_id ON series_index(id)")
                db.execSQL(
                    """UPDATE media_metadata SET revision = revision + 1
                        WHERE kind = 'series' AND lastSuccessfulRefreshAt IS NOT NULL""",
                )
            }
        }

        fun create(context: Context, suffix: String = ""): PopcornMediaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                PopcornMediaDatabase::class.java,
                "popcorn-media$suffix.db",
            ).addMigrations(*migrations).build()
    }
}

// Fire OS on API 28 predates SQLite window functions. Materialize the same bounded
// title order as the legacy reader, after conflicting provider IDs have been resolved.
internal fun SupportSQLiteDatabase.insertSeriesIndex() {
    execSQL(
        """INSERT INTO series_index(categoryId, id)
            SELECT categoryId, id FROM (SELECT $TITLE_COLUMNS FROM media_items WHERE kind = 'series')
            ORDER BY sortOrder, name COLLATE NOCASE, id""",
    )
}
