package com.popcorn.live.cache

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.ProfileId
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
class UserLibraryDaoTest {
    @Test
    fun watchedStateAndResumeAreUpdatedAtomicallyAndPersistAfterReopening() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "test-user-watched.db"
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder(context, PopcornUserDatabase::class.java, name).build()
        var db = open()
        try {
            var store = RoomUserLibraryStore(db.userLibraryDao())
            val progress = PlaybackProgress(
                LibraryItemKind.Series, "episode-1", "42", "Une histoire", null, "mp4",
                90_000L, 2_400_000L, 100L,
            )
            store.recordProgress(progress)
            assertEquals(listOf("episode-1"), store.progress(LibraryItemKind.Series).first().map { it.itemId })
            store.setEpisodeWatched("42", "episode-1", true)
            assertEquals(emptyList<PlaybackProgress>(), store.progress(LibraryItemKind.Series).first())
            db.close()
            db = open()
            store = RoomUserLibraryStore(db.userLibraryDao())
            assertEquals(setOf("episode-1"), store.watchedEpisodeIds().first())
            assertEquals(setOf("42"), store.watchedSeriesIds().first())
            store.recordProgress(progress)
            assertEquals(setOf("episode-1"), store.watchedEpisodeIds().first())
            store.setEpisodeWatched("42", "episode-1", false)
            assertEquals(emptySet<String>(), store.watchedEpisodeIds().first())
            assertEquals(emptySet<String>(), store.watchedSeriesIds().first())
            assertEquals(1, store.progress(LibraryItemKind.Series).first().size)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun completionRequiresNinetyPercentAndTheLastMinuteAndKeepsUnknownDurationResume() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornUserDatabase::class.java,
        ).build()
        try {
            val store = RoomUserLibraryStore(db.userLibraryDao())
            val progress = PlaybackProgress(
                LibraryItemKind.Series, "episode-1", "42", "Une histoire", null, "mp4",
                2_160_000L, 2_400_000L, 100L,
            )
            store.recordProgress(progress)
            assertEquals(emptySet<String>(), store.watchedEpisodeIds().first())
            assertEquals(1, store.progress(LibraryItemKind.Series).first().size)
            store.recordProgress(progress.copy(positionMillis = 2_340_000L))
            assertEquals(setOf("episode-1"), store.watchedEpisodeIds().first())
            assertEquals(0, store.progress(LibraryItemKind.Series).first().size)
            store.recordProgress(progress.copy(itemId = "short", positionMillis = 1_000L, durationMillis = 45_000L))
            assertEquals(setOf("episode-1"), store.watchedEpisodeIds().first())
            store.recordProgress(progress.copy(itemId = "short", positionMillis = 44_000L, durationMillis = 45_000L))
            assertEquals(setOf("episode-1", "short"), store.watchedEpisodeIds().first())
            store.recordProgress(progress.copy(itemId = "unknown", positionMillis = 90_000L, durationMillis = 0L))
            assertEquals("unknown", store.progress(LibraryItemKind.Series).first().single().itemId)
        } finally {
            db.close()
        }
    }

    @Test
    fun keepsFavoritesProgressLastPlaybackAndWatchedEpisodesSeparate() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PopcornUserDatabase::class.java,
        ).build()

        try {
            val dao = db.userLibraryDao()
            val chloe = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.Chloe))
            val florian = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.Florian))
            val progress = PlaybackProgress(
                LibraryItemKind.Series, "episode-1", "42", "Une histoire", null, "mp4",
                90_000L, 2_400_000L, 100L,
            )
            val florianProgress = progress.copy(positionMillis = 240_000L, updatedAtMillis = 200L)
            chloe.setFavorite(LibraryItemKind.Movies, "51", true)
            florian.setFavorite(LibraryItemKind.Movies, "51", true)
            assertTrue(chloe.isFavorite(LibraryItemKind.Movies, "51"))
            chloe.setFavorite(LibraryItemKind.Movies, "51", false)
            assertEquals(emptySet<String>(), chloe.favorites(LibraryItemKind.Movies).first())
            assertEquals(setOf("51"), florian.favorites(LibraryItemKind.Movies).first())

            chloe.recordProgress(progress)
            florian.recordProgress(florianProgress)
            assertEquals(listOf(progress), chloe.progress(LibraryItemKind.Series).first())
            assertEquals(listOf(florianProgress), florian.progress(LibraryItemKind.Series).first())

            chloe.recordLastPlayback(LibraryItemKind.Live, "7")
            florian.recordLastPlayback(LibraryItemKind.Live, "8")
            assertEquals("7", chloe.lastPlayback(LibraryItemKind.Live).first())
            assertEquals("8", florian.lastPlayback(LibraryItemKind.Live).first())

            chloe.setEpisodeWatched("42", "episode-1", true)
            assertEquals(setOf("episode-1"), chloe.watchedEpisodeIds().first())
            assertEquals(emptyList<PlaybackProgress>(), chloe.progress(LibraryItemKind.Series).first())
            assertEquals(emptySet<String>(), florian.watchedEpisodeIds().first())
            assertEquals(listOf(florianProgress), florian.progress(LibraryItemKind.Series).first())

            florian.recordProgress(florianProgress.copy(positionMillis = 2_400_000L))
            chloe.setEpisodeWatched("42", "episode-1", false)
            assertEquals(emptySet<String>(), chloe.watchedEpisodeIds().first())
            assertEquals(setOf("episode-1"), florian.watchedEpisodeIds().first())
            assertEquals(emptyList<PlaybackProgress>(), florian.progress(LibraryItemKind.Series).first())
            assertFalse(dao.hasPendingLegacy())
        } finally {
            db.close()
        }
    }

    @Test
    fun refusesToMergeIntoAnExistingLibraryAndOnlyOneConcurrentClaimSucceeds() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornUserDatabase::class.java,
        ).build()

        try {
            val dao = db.userLibraryDao()
            val legacy = RoomUserLibraryStore(dao)
            val chloe = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.Chloe))
            val florian = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.Florian))
            val chloeId = ProfileId.Chloe.storageKey
            val florianId = ProfileId.Florian.storageKey
            assertEquals(LegacyClaimResult.NoPendingHistory, dao.claimLegacy(chloeId))
            legacy.recordLastPlayback(LibraryItemKind.Live, "7")
            chloe.setFavorite(LibraryItemKind.Movies, "51", true)
            assertEquals(LegacyClaimResult.TargetNotEmpty, dao.claimLegacy(chloeId))
            assertEquals("7", legacy.lastPlayback(LibraryItemKind.Live).first())
            assertNull(chloe.lastPlayback(LibraryItemKind.Live).first())
            assertTrue(dao.hasPendingLegacy())

            chloe.setFavorite(LibraryItemKind.Movies, "51", false)
            val (chloeResult, florianResult) = awaitAll(
                async { dao.claimLegacy(chloeId) },
                async { dao.claimLegacy(florianId) },
            )
            assertEquals(
                setOf(LegacyClaimResult.Claimed, LegacyClaimResult.NoPendingHistory), setOf(chloeResult, florianResult),
            )
            assertEquals(
                if (chloeResult == LegacyClaimResult.Claimed) "7" else null, chloe.lastPlayback(LibraryItemKind.Live).first(),
            )
            assertEquals(
                if (florianResult == LegacyClaimResult.Claimed) "7" else null, florian.lastPlayback(LibraryItemKind.Live).first(),
            )
            assertFalse(dao.hasPendingLegacy())
        } finally {
            db.close()
        }
    }

    @Test
    fun failedClaimRollsBackTablesAlreadyTransferred() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornUserDatabase::class.java,
        ).build()

        try {
            val dao = db.userLibraryDao()
            val legacy = RoomUserLibraryStore(dao)
            val chloe = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.Chloe))
            legacy.setFavorite(LibraryItemKind.Movies, "51", true)
            legacy.recordLastPlayback(LibraryItemKind.Live, "7")
            db.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_claim BEFORE UPDATE OF profileId ON last_playback
                BEGIN
                    SELECT RAISE(ABORT, 'claim failed');
                END
                """.trimIndent(),
            )

            try {
                dao.claimLegacy(ProfileId.Chloe.storageKey)
                fail("Claim must report the database failure")
            } catch (_: SQLiteConstraintException) {
                assertEquals(setOf("51"), legacy.favorites(LibraryItemKind.Movies).first())
                assertEquals(emptySet<String>(), chloe.favorites(LibraryItemKind.Movies).first())
                assertEquals("7", legacy.lastPlayback(LibraryItemKind.Live).first())
                assertTrue(dao.hasPendingLegacy())
            }

            db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_claim")
            assertEquals(LegacyClaimResult.Claimed, dao.claimLegacy(ProfileId.Chloe.storageKey))
            assertEquals(setOf("51"), chloe.favorites(LibraryItemKind.Movies).first())
            assertEquals("7", chloe.lastPlayback(LibraryItemKind.Live).first())
        } finally {
            db.close()
        }
    }
}
