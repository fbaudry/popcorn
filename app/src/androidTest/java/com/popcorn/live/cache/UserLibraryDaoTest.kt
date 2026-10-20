package com.popcorn.live.cache

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
    fun storesFavoritesProgressAndLastPlayback() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PopcornUserDatabase::class.java,
        ).build()

        try {
            val dao = db.userLibraryDao()

            dao.upsertFavorite(
                FavoriteEntity(
                    kind = "movies",
                    itemId = "42",
                    createdAtMillis = 100L,
                ),
            )
            dao.upsertProgress(
                PlaybackProgressEntity(
                    kind = "movies",
                    itemId = "42",
                    parentId = null,
                    title = "Movie One",
                    imageUrl = "https://example.com/movie.jpg",
                    containerExtension = "mkv",
                    positionMillis = 60_000L,
                    durationMillis = 120_000L,
                    updatedAtMillis = 200L,
                ),
            )
            dao.upsertLastPlayback(
                LastPlaybackEntity(
                    kind = "live",
                    itemId = "36475",
                    updatedAtMillis = 300L,
                ),
            )

            assertEquals(listOf("42"), dao.observeFavorites("movies").first().map { row -> row.itemId })
            assertEquals("Movie One", dao.observeProgress("movies").first().single().title)
            assertEquals("36475", dao.observeLastPlayback("live").first()?.itemId)
        } finally {
            db.close()
        }
    }
}
