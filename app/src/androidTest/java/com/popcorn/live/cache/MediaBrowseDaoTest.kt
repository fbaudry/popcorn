package com.popcorn.live.cache

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class MediaBrowseDaoTest {
    @Test
    fun readsAllTitleBatchesWithoutHydratingArtworkOrPlotsAndBoundsOldRows() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db.mediaCatalogDao(), db.mediaBrowseDao())
            val movieFirst = item(42, "Aventure à Paris", sortOrder = -1).copy(
                plot = "Synopsis normal à conserver.",
                genre = "Aventure",
                rating = "8.0",
                posterUrl = "https://example.test/affiche.jpg",
            )
            val movieLast = item(650, "Film à retrouver", sortOrder = 650).copy(
                plot = "🎞".repeat(55_000),
                posterUrl = "https://example.test/" + "é".repeat(4_200),
                containerExtension = "x".repeat(33),
            )
            val movies = (1..650).map { id ->
                when (id) {
                    movieFirst.id -> movieFirst
                    movieLast.id -> movieLast
                    else -> item(id, "Film $id")
                }
            }
            val series = item(42, "Une série", kind = MediaKind.Series)
            store.replaceCatalog(MediaKind.Movies, emptyList(), movies, refreshedAtMillis = 10L)
            store.replaceCatalog(MediaKind.Series, emptyList(), listOf(series), refreshedAtMillis = 20L)

            val ids = mutableListOf<Int>()
            store.scanTitles(MediaKind.Movies) { title ->
                ids += title.id
                assertNull(title.plot)
                assertNull(title.posterUrl)
                assertNull(title.genre)
                assertNull(title.rating)
            }
            assertEquals((1..650).toList(), ids)
            assertEquals(listOf(series), store.items(MediaKind.Series).first())
            val lightCatalog = store.items(MediaKind.Movies).first()
            assertEquals(650, lightCatalog.size)
            assertEquals(movieFirst.copy(posterUrl = null, plot = null, genre = null, rating = null), lightCatalog.first())
            assertEquals("Film à retrouver", lightCatalog.last().name)
            assertNull(lightCatalog.last().containerExtension)

            val preview = store.cachedMoviePreview(200)
            assertEquals(80, preview.size)
            assertEquals(movieFirst.copy(plot = null), preview.first())
            assertTrue(preview.all { it.plot == null })
            assertEquals(listOf(movieFirst.posterUrl), db.mediaBrowseDao().artworkUrls("movies", 650))
            assertEquals(emptyList<String>(), db.mediaBrowseDao().artworkUrls("movies", -1))
            assertEquals(movieFirst, store.item(MediaKind.Movies, movieFirst.id))
            assertEquals(series, store.item(MediaKind.Series, series.id))
            val boundedDetails = store.item(MediaKind.Movies, movieLast.id)
            assertNotNull(boundedDetails)
            assertEquals("🎞".repeat(16_384), boundedDetails?.plot)
            assertNull(boundedDetails?.posterUrl)
            assertNull(boundedDetails?.containerExtension)
            assertNull(store.item(MediaKind.Series, movieLast.id))
        }
    }

    @Test
    fun preservesSqliteOrderingAndOnlyEmitsForAReplacementOfItsKind() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db.mediaCatalogDao(), db.mediaBrowseDao())
            val movies = listOf(
                item(5, "école", sortOrder = 0),
                item(4, "alpha", sortOrder = 0),
                item(3, "Alpha", sortOrder = 0),
                item(Int.MIN_VALUE, "École", sortOrder = 0),
                item(Int.MAX_VALUE, "Zèbre", sortOrder = -1),
            )
            store.replaceCatalog(MediaKind.Movies, emptyList(), movies, refreshedAtMillis = 10L)
            val updates = Channel<List<MediaItem>>(Channel.UNLIMITED)
            val collecting = launch { store.items(MediaKind.Movies).collect { updates.send(it) } }
            try {
                val initial = withTimeout(5_000) { updates.receive() }
                assertEquals(listOf(Int.MAX_VALUE, 3, 4, Int.MIN_VALUE, 5), initial.map { it.id })
                assertEquals(store.cachedMoviePreview(20), initial)

                store.replaceCatalog(MediaKind.Series, emptyList(), listOf(item(3, "Série", MediaKind.Series)), 80L)
                store.recordRefreshError(MediaKind.Movies, "Échec sans remplacement")
                val replacement = listOf(item(9, "Film actualisé"))
                store.replaceCatalog(MediaKind.Movies, emptyList(), replacement, refreshedAtMillis = 10L)
                assertEquals(replacement, withTimeout(5_000) { updates.receive() })
            } finally {
                collecting.cancelAndJoin()
            }
        }
    }

    @Test
    fun anUpdateCannotMixTitlePagesFromDifferentCatalogs() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db.mediaCatalogDao(), db.mediaBrowseDao())
            val original = (1..640).map { id -> item(id, "Ancien film $id") }
            val replacement = original.map { it.copy(name = "Nouveau film ${it.id}") }
            store.replaceCatalog(MediaKind.Movies, emptyList(), original, refreshedAtMillis = 10L)
            val firstRow = CompletableDeferred<Unit>()
            val replacementStarted = CountDownLatch(1)
            val scan = async(Dispatchers.IO) {
                buildList {
                    store.scanTitles(MediaKind.Movies) { title ->
                        if (isEmpty()) {
                            firstRow.complete(Unit)
                            assertTrue(replacementStarted.await(5, TimeUnit.SECONDS))
                        }
                        add(title)
                    }
                }
            }
            val update = async(Dispatchers.IO) {
                withTimeout(5_000) { firstRow.await() }
                replacementStarted.countDown()
                store.replaceCatalog(MediaKind.Movies, emptyList(), replacement, refreshedAtMillis = 20L)
            }

            assertEquals(original, scan.await())
            update.await()
            assertEquals(replacement, store.items(MediaKind.Movies).first())
        }
    }

    private suspend fun withDatabase(test: suspend (PopcornMediaDatabase) -> Unit) {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornMediaDatabase::class.java,
        ).build()
        try {
            test(database)
        } finally {
            database.close()
        }
    }

    private fun item(id: Int, name: String, kind: MediaKind = MediaKind.Movies, sortOrder: Int = id) = MediaItem(
        id = id, kind = kind, name = name, categoryId = "fr", posterUrl = null,
        plot = null, genre = null, rating = null, releaseDate = "2026-03-01", containerExtension = "mp4",
        sortOrder = sortOrder,
    )
}
