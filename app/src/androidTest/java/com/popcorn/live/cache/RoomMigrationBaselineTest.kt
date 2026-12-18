package com.popcorn.live.cache

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMigrationBaselineTest {
    @get:Rule
    val liveHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PopcornDatabase::class.java,
    )

    @get:Rule
    val mediaHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PopcornMediaDatabase::class.java,
    )

    @get:Rule
    val userHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PopcornUserDatabase::class.java,
    )

    @Test
    fun liveCatalogSchemaVersionOneOpensAsLatest() {
        liveHelper.createDatabase(LIVE_DATABASE_NAME, 1).close()

        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PopcornDatabase::class.java,
            LIVE_DATABASE_NAME,
        ).build()
        try {
            database.openHelper.writableDatabase
        } finally {
            database.close()
        }
    }

    @Test
    fun mediaCatalogSchemaVersionOneOpensAsLatest() {
        mediaHelper.createDatabase(MEDIA_DATABASE_NAME, 1).close()

        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PopcornMediaDatabase::class.java,
            MEDIA_DATABASE_NAME,
        ).build()
        try {
            database.openHelper.writableDatabase
        } finally {
            database.close()
        }
    }

    @Test
    fun userLibrarySchemaVersionOnePreservesRowsUnderLegacyOwner() = runBlocking {
        userHelper.createDatabase(USER_DATABASE_V1_NAME, 1).use { database ->
            database.execSQL("INSERT INTO favorites VALUES ('series', '42', 100)")
            database.execSQL("INSERT INTO playback_progress VALUES ('series', 'episode-1', '42', 'Une histoire', NULL, 'mp4', 90000, 2400000, 200)")
            database.execSQL("INSERT INTO last_playback VALUES ('live', '7', 300)")
        }
        userHelper.runMigrationsAndValidate(
            USER_DATABASE_V1_NAME, 3, true, PopcornUserDatabase.MIGRATION_1_2, PopcornUserDatabase.MIGRATION_2_3,
        ).close()

        withUserDatabase(USER_DATABASE_V1_NAME) { database ->
            val dao = database.userLibraryDao()
            val legacyId = LibraryOwner.Legacy.storageKey
            assertTrue(dao.hasPendingLegacy())
            assertEquals(listOf(FavoriteEntity(legacyId, "series", "42", 100L)), dao.observeFavorites(legacyId, "series").first())
            assertEquals(
                listOf(PlaybackProgressEntity(legacyId, "series", "episode-1", "42", "Une histoire", null, "mp4", 90_000L, 2_400_000L, 200L)),
                dao.observeProgress(legacyId, "series").first(),
            )
            assertEquals(LastPlaybackEntity(legacyId, "live", "7", 300L), dao.observeLastPlayback(legacyId, "live").first())
            assertEquals(emptyList<String>(), dao.observeWatchedEpisodeIds(legacyId).first())
        }
    }

    @Test
    fun userLibrarySchemaVersionTwoKeepsHistoryPendingUntilExplicitClaim() = runBlocking {
        userHelper.createDatabase(USER_DATABASE_V2_NAME, 2).use { database ->
            database.execSQL("INSERT INTO favorites VALUES ('movies', '51', 101)")
            database.execSQL("INSERT INTO playback_progress VALUES ('movies', '51', NULL, 'Un film', 'https://example.com/film.jpg', NULL, 125000, 5400000, 201)")
            database.execSQL("INSERT INTO last_playback VALUES ('live', '8', 301)")
            database.execSQL("INSERT INTO watched_episodes VALUES ('episode-2', '43', 401)")
        }
        userHelper.runMigrationsAndValidate(
            USER_DATABASE_V2_NAME, 3, true, PopcornUserDatabase.MIGRATION_2_3,
        ).close()

        val firstOwnerId = ProfileId.First.storageKey
        val secondOwnerId = ProfileId.Second.storageKey
        withUserDatabase(USER_DATABASE_V2_NAME) { database ->
            val dao = database.userLibraryDao()
            assertTrue(dao.hasPendingLegacy())
            assertEquals(emptyList<FavoriteEntity>(), dao.observeFavorites(firstOwnerId, "movies").first())
            assertEquals(emptyList<String>(), dao.observeWatchedEpisodeIds(secondOwnerId).first())
            // Going back from the prompt leaves this database pending.
        }

        withUserDatabase(USER_DATABASE_V2_NAME) { database ->
            val dao = database.userLibraryDao()
            assertTrue(dao.hasPendingLegacy())
            assertEquals(LegacyClaimResult.Claimed, dao.claimLegacy(firstOwnerId))
            assertFalse(dao.hasPendingLegacy())
            assertEquals(LegacyClaimResult.NoPendingHistory, dao.claimLegacy(secondOwnerId))
            assertEquals(listOf(FavoriteEntity(firstOwnerId, "movies", "51", 101L)), dao.observeFavorites(firstOwnerId, "movies").first())
            assertEquals(
                listOf(PlaybackProgressEntity(firstOwnerId, "movies", "51", null, "Un film", "https://example.com/film.jpg", null, 125_000L, 5_400_000L, 201L)),
                dao.observeProgress(firstOwnerId, "movies").first(),
            )
            assertEquals(LastPlaybackEntity(firstOwnerId, "live", "8", 301L), dao.observeLastPlayback(firstOwnerId, "live").first())
            database.openHelper.readableDatabase.query("SELECT profileId, episodeId, seriesId, watchedAtMillis FROM watched_episodes").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals(firstOwnerId, cursor.getString(0))
                assertEquals("episode-2", cursor.getString(1))
                assertEquals("43", cursor.getString(2))
                assertEquals(401L, cursor.getLong(3))
            }
        }
    }

    private suspend fun withUserDatabase(name: String, test: suspend (PopcornUserDatabase) -> Unit) {
        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornUserDatabase::class.java, name,
        ).addMigrations(PopcornUserDatabase.MIGRATION_1_2, PopcornUserDatabase.MIGRATION_2_3).build()
        try {
            test(database)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val LIVE_DATABASE_NAME = "migration-live.db"
        const val MEDIA_DATABASE_NAME = "migration-media.db"
        const val USER_DATABASE_V1_NAME = "migration-user-v1.db"
        const val USER_DATABASE_V2_NAME = "migration-user-v2.db"
    }
}
