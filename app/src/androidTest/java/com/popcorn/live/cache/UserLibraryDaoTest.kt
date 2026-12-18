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
            store.recordProgress(progress)
            assertEquals(setOf("episode-1"), store.watchedEpisodeIds().first())
            store.setEpisodeWatched("42", "episode-1", false)
            assertEquals(emptySet<String>(), store.watchedEpisodeIds().first())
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
            val firstOwner = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.First))
            val secondOwner = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.Second))
            val progress = PlaybackProgress(
                LibraryItemKind.Series, "episode-1", "42", "Une histoire", null, "mp4",
                90_000L, 2_400_000L, 100L,
            )
            val secondOwnerProgress = progress.copy(positionMillis = 240_000L, updatedAtMillis = 200L)
            firstOwner.setFavorite(LibraryItemKind.Movies, "51", true)
            secondOwner.setFavorite(LibraryItemKind.Movies, "51", true)
            assertTrue(firstOwner.isFavorite(LibraryItemKind.Movies, "51"))
            firstOwner.setFavorite(LibraryItemKind.Movies, "51", false)
            assertEquals(emptySet<String>(), firstOwner.favorites(LibraryItemKind.Movies).first())
            assertEquals(setOf("51"), secondOwner.favorites(LibraryItemKind.Movies).first())

            firstOwner.recordProgress(progress)
            secondOwner.recordProgress(secondOwnerProgress)
            assertEquals(listOf(progress), firstOwner.progress(LibraryItemKind.Series).first())
            assertEquals(listOf(secondOwnerProgress), secondOwner.progress(LibraryItemKind.Series).first())

            firstOwner.recordLastPlayback(LibraryItemKind.Live, "7")
            secondOwner.recordLastPlayback(LibraryItemKind.Live, "8")
            assertEquals("7", firstOwner.lastPlayback(LibraryItemKind.Live).first())
            assertEquals("8", secondOwner.lastPlayback(LibraryItemKind.Live).first())

            firstOwner.setEpisodeWatched("42", "episode-1", true)
            assertEquals(setOf("episode-1"), firstOwner.watchedEpisodeIds().first())
            assertEquals(emptyList<PlaybackProgress>(), firstOwner.progress(LibraryItemKind.Series).first())
            assertEquals(emptySet<String>(), secondOwner.watchedEpisodeIds().first())
            assertEquals(listOf(secondOwnerProgress), secondOwner.progress(LibraryItemKind.Series).first())

            secondOwner.recordProgress(secondOwnerProgress.copy(positionMillis = 2_400_000L))
            firstOwner.setEpisodeWatched("42", "episode-1", false)
            assertEquals(emptySet<String>(), firstOwner.watchedEpisodeIds().first())
            assertEquals(setOf("episode-1"), secondOwner.watchedEpisodeIds().first())
            assertEquals(emptyList<PlaybackProgress>(), secondOwner.progress(LibraryItemKind.Series).first())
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
            val firstOwner = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.First))
            val secondOwner = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.Second))
            val firstOwnerId = ProfileId.First.storageKey
            val secondOwnerId = ProfileId.Second.storageKey
            assertEquals(LegacyClaimResult.NoPendingHistory, dao.claimLegacy(firstOwnerId))
            legacy.recordLastPlayback(LibraryItemKind.Live, "7")
            firstOwner.setFavorite(LibraryItemKind.Movies, "51", true)
            assertEquals(LegacyClaimResult.TargetNotEmpty, dao.claimLegacy(firstOwnerId))
            assertEquals("7", legacy.lastPlayback(LibraryItemKind.Live).first())
            assertNull(firstOwner.lastPlayback(LibraryItemKind.Live).first())
            assertTrue(dao.hasPendingLegacy())

            firstOwner.setFavorite(LibraryItemKind.Movies, "51", false)
            val (firstOwnerResult, secondOwnerResult) = awaitAll(
                async { dao.claimLegacy(firstOwnerId) },
                async { dao.claimLegacy(secondOwnerId) },
            )
            assertEquals(
                setOf(LegacyClaimResult.Claimed, LegacyClaimResult.NoPendingHistory), setOf(firstOwnerResult, secondOwnerResult),
            )
            assertEquals(
                if (firstOwnerResult == LegacyClaimResult.Claimed) "7" else null, firstOwner.lastPlayback(LibraryItemKind.Live).first(),
            )
            assertEquals(
                if (secondOwnerResult == LegacyClaimResult.Claimed) "7" else null, secondOwner.lastPlayback(LibraryItemKind.Live).first(),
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
            val firstOwner = RoomUserLibraryStore(dao, LibraryOwner.Named(ProfileId.First))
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
                dao.claimLegacy(ProfileId.First.storageKey)
                fail("Claim must report the database failure")
            } catch (_: SQLiteConstraintException) {
                assertEquals(setOf("51"), legacy.favorites(LibraryItemKind.Movies).first())
                assertEquals(emptySet<String>(), firstOwner.favorites(LibraryItemKind.Movies).first())
                assertEquals("7", legacy.lastPlayback(LibraryItemKind.Live).first())
                assertTrue(dao.hasPendingLegacy())
            }

            db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_claim")
            assertEquals(LegacyClaimResult.Claimed, dao.claimLegacy(ProfileId.First.storageKey))
            assertEquals(setOf("51"), firstOwner.favorites(LibraryItemKind.Movies).first())
            assertEquals("7", firstOwner.lastPlayback(LibraryItemKind.Live).first())
        } finally {
            db.close()
        }
    }
}
