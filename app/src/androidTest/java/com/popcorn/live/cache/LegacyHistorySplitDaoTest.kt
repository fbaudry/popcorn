package com.popcorn.live.cache

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LegacyHistorySplitDaoTest {
    @Test
    fun splitsOnlySportsLiveRowsAndPreservesTheOtherLibraryData() = runBlocking {
        withDatabase { db ->
            val dao = db.userLibraryDao()
            val split = db.legacyHistorySplitDao()

            val sportsFavorite = FavoriteEntity("legacy", "live", "42", 10L)
            val otherSportsFavorite = FavoriteEntity("legacy", "live", "777", 11L)
            val standardFavorite = FavoriteEntity("legacy", "live", "7", 12L)
            val movieFavorite = FavoriteEntity("legacy", "movies", "42", 13L)
            listOf(sportsFavorite, otherSportsFavorite, standardFavorite, movieFavorite).forEach { dao.upsertFavorite(it) }

            val sportsProgress = PlaybackProgressEntity(
                "legacy", "live", "42", null, "En direct", null, null, 36_000L, 0L, 20L,
            )
            val standardProgress = sportsProgress.copy(itemId = "7", title = "Journal", updatedAtMillis = 21L)
            val movieProgress = sportsProgress.copy(
                kind = "movies", title = "Le film", containerExtension = "mp4", durationMillis = 3_600_000L,
            )
            val seriesProgress = sportsProgress.copy(kind = "series", parentId = "99", title = "L’épisode")
            listOf(sportsProgress, standardProgress, movieProgress, seriesProgress).forEach { dao.upsertProgress(it) }

            val sportsLast = LastPlaybackEntity("legacy", "live", "42", 31L)
            val movieLast = LastPlaybackEntity("legacy", "movies", "42", 32L)
            val seriesLast = LastPlaybackEntity("legacy", "series", "42", 33L)
            listOf(sportsLast, movieLast, seriesLast).forEach { dao.upsertLastPlayback(it) }
            dao.upsertWatchedEpisode(WatchedEpisodeEntity("legacy", "42", "88", 34L))

            // Both the ID beyond the first batch and the duplicate sports ID are intentional.
            val sportIds = listOf("42") + (0 until 1_000).map { "unreferenced-$it" } + listOf("777", "42")
            assertEquals(listOf("42", "7", "777"), split.legacyLiveChannelIds())
            assertEquals(LegacySplitCounts(chloe = 8, florian = 4), split.previewLegacySplit(sportIds))
            assertEquals(sportsFavorite, dao.favorite("legacy", "live", "42"))
            assertNull(dao.favorite("florian", "live", "42"))

            assertEquals(LegacyClaimResult.Claimed, split.splitLegacy(sportIds))
            assertEquals(
                listOf(otherSportsFavorite.copy(profileId = "florian"), sportsFavorite.copy(profileId = "florian")),
                dao.observeFavorites("florian", "live").first(),
            )
            assertEquals(standardFavorite.copy(profileId = "chloe"), dao.favorite("chloe", "live", "7"))
            assertEquals(movieFavorite.copy(profileId = "chloe"), dao.favorite("chloe", "movies", "42"))
            assertNull(dao.favorite("florian", "movies", "42"))
            assertEquals(sportsProgress.copy(profileId = "florian"), dao.progress("florian", "live", "42"))
            assertEquals(standardProgress.copy(profileId = "chloe"), dao.progress("chloe", "live", "7"))
            assertEquals(movieProgress.copy(profileId = "chloe"), dao.progress("chloe", "movies", "42"))
            assertEquals(seriesProgress.copy(profileId = "chloe"), dao.progress("chloe", "series", "42"))
            assertEquals(sportsLast.copy(profileId = "florian"), dao.observeLastPlayback("florian", "live").first())
            assertNull(dao.observeLastPlayback("chloe", "live").first())
            assertEquals(movieLast.copy(profileId = "chloe"), dao.observeLastPlayback("chloe", "movies").first())
            assertEquals(seriesLast.copy(profileId = "chloe"), dao.observeLastPlayback("chloe", "series").first())
            db.openHelper.readableDatabase.query(
                "SELECT profileId, episodeId, seriesId, watchedAtMillis FROM watched_episodes",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("chloe", cursor.getString(0))
                assertEquals("42", cursor.getString(1))
                assertEquals("88", cursor.getString(2))
                assertEquals(34L, cursor.getLong(3))
                assertFalse(cursor.moveToNext())
            }
            assertFalse(dao.hasPendingLegacy())
            assertEquals(emptyList<String>(), split.legacyLiveChannelIds())
            assertEquals(LegacySplitCounts(chloe = 0, florian = 0), split.previewLegacySplit(sportIds))
            assertEquals(LegacyClaimResult.NoPendingHistory, split.splitLegacy(listOf("7")))
            assertEquals(sportsLast.copy(profileId = "florian"), dao.observeLastPlayback("florian", "live").first())
        }
    }

    @Test
    fun concurrentSplitsWithNoSportsMoveTheLastLiveChannelToChloeOnce() = runBlocking {
        withDatabase { db ->
            val dao = db.userLibraryDao()
            val split = db.legacyHistorySplitDao()
            val standardLast = LastPlaybackEntity("legacy", "live", "7", 10L)
            dao.upsertLastPlayback(standardLast)
            assertEquals(listOf("7"), split.legacyLiveChannelIds())
            assertEquals(LegacySplitCounts(chloe = 1, florian = 0), split.previewLegacySplit(emptyList()))

            val results = awaitAll(
                async { split.splitLegacy(emptyList()) },
                async { split.splitLegacy(emptyList()) },
            )

            assertEquals(setOf(LegacyClaimResult.Claimed, LegacyClaimResult.NoPendingHistory), results.toSet())
            assertEquals(standardLast.copy(profileId = "chloe"), dao.observeLastPlayback("chloe", "live").first())
            assertNull(dao.observeLastPlayback("florian", "live").first())
        }
    }

    @Test
    fun rejectsTheSplitIfEitherDestinationAlreadyContainsData() = runBlocking {
        withDatabase { db ->
            val dao = db.userLibraryDao()
            val split = db.legacyHistorySplitDao()
            val sportsFavorite = FavoriteEntity("legacy", "live", "42", 10L)
            dao.upsertFavorite(sportsFavorite)
            for (owner in listOf("chloe", "florian")) {
                val existing = FavoriteEntity(owner, "movies", "88", 11L)
                dao.upsertFavorite(existing)

                assertEquals(LegacyClaimResult.TargetNotEmpty, split.splitLegacy(listOf("42")))
                assertEquals(existing, dao.favorite(owner, "movies", "88"))
                assertEquals(sportsFavorite, dao.favorite("legacy", "live", "42"))
                assertNull(dao.favorite("florian", "live", "42"))

                dao.deleteFavorite(owner, "movies", "88")
            }
        }
    }

    @Test
    fun rejectedTransferRollsBackBothDestinationsAndCanBeRetried() = runBlocking {
        withDatabase { db ->
            val dao = db.userLibraryDao()
            val split = db.legacyHistorySplitDao()
            val sportsFavorite = FavoriteEntity("legacy", "live", "42", 10L)
            val movieFavorite = FavoriteEntity("legacy", "movies", "42", 11L)
            dao.upsertFavorite(sportsFavorite)
            dao.upsertFavorite(movieFavorite)
            dao.upsertWatchedEpisode(WatchedEpisodeEntity("legacy", "ep-1", "series-1", 12L))
            db.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_split BEFORE UPDATE OF profileId ON watched_episodes
                BEGIN
                    SELECT RAISE(ABORT, 'split failed');
                END
                """.trimIndent(),
            )

            try {
                split.splitLegacy(listOf("42"))
                fail("Split must report the database failure")
            } catch (_: SQLiteConstraintException) {
                assertEquals(LegacySplitCounts(chloe = 2, florian = 1), split.previewLegacySplit(listOf("42")))
                assertEquals(sportsFavorite, dao.favorite("legacy", "live", "42"))
                assertEquals(movieFavorite, dao.favorite("legacy", "movies", "42"))
                assertNull(dao.favorite("florian", "live", "42"))
                assertNull(dao.favorite("chloe", "movies", "42"))
            }

            db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_split")
            assertEquals(LegacyClaimResult.Claimed, split.splitLegacy(listOf("42")))
            assertEquals(sportsFavorite.copy(profileId = "florian"), dao.favorite("florian", "live", "42"))
            assertEquals(movieFavorite.copy(profileId = "chloe"), dao.favorite("chloe", "movies", "42"))
            assertEquals(listOf("ep-1"), dao.observeWatchedEpisodeIds("chloe").first())
            assertFalse(dao.hasPendingLegacy())
        }
    }

    private suspend fun withDatabase(test: suspend (PopcornUserDatabase) -> Unit) {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornUserDatabase::class.java,
        ).build()
        try {
            test(database)
        } finally {
            database.close()
        }
    }
}
