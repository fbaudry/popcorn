package com.popcorn.live.cache

import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieAnchor
import com.popcorn.live.catalog.MovieScope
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
import org.junit.Assert.assertFalse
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
    fun categoryCardsMatchFirstPageBeyondGlobalPreviewAndOnlyLoadVisibleEditions() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            val id = "category:'?/01"
            val head = (1..80).map { item(it, "Titre $it") }
            val rest = (81..111).map {
                val title = when (it) {
                    81 -> "|FR| Le départ (2023) VFF"
                    82 -> "|FR| Le départ (2023) VFQ"
                    else -> "Titre $it"
                }
                item(it, title).copy(categoryId = id, genre = "Drame", plot = "Synopsis", posterUrl = "image-$it")
            }
            val categories = List(63) { "cat $it" } + id
            val movies = head + rest + categories.dropLast(1).mapIndexed { index, key ->
                item(200 + index, "Autre $index").copy(categoryId = key)
            }
            store.replaceCatalog(MediaKind.Movies, emptyList(), movies, 20L)
            store.replaceCatalog(MediaKind.Series, emptyList(), movies.map { it.copy(kind = MediaKind.Series) }, 20L)
            val first = store.open(MovieScope(1, id, groupEditions = true)).page(null, 0)!!
            val series = store.openSeries(1, id, null).page(null, 0)!!
            assertEquals(head, store.cachedMoviePreview(200))
            assertEquals(listOf(81, 83, 84), first.items.take(3).map { it.id })
            assertEquals(listOf(81, 82, 83), series.items.take(3).map { it.id })
            for (kind in MediaKind.entries) {
                val page = if (kind == MediaKind.Movies) first else series
                val preview = store.categoryPreview(kind, id, 100)
                assertEquals(page.items.take(8), preview)
                assertTrue(preview.all { it.plot == null && it.posterUrl != null && it.kind == kind })
                assertEquals(preview.take(2), store.categoryPreview(kind, id, 2))
                assertTrue(store.categoryPreview(kind, "missing", 8).isEmpty())
                val samples = store.categorySamples(kind, categories)
                assertEquals(categories.toSet(), samples.keys)
                assertEquals(preview.take(3).map { it.copy(posterUrl = null) }, samples.getValue(id))
                assertTrue(samples.values.all { cards -> cards.all { it.plot == null && it.posterUrl == null } })
            }
        }
    }

    @Test
    fun seriesWindowsSeekInBothDirectionsAndRejectOldRevisionEvenAtSameTimestamp() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            val kind = MediaKind.Series
            val original = (1..220).map { id ->
                item(id, "Série $id", kind).copy(categoryId = if (id % 2 == 0) "02" else "2", plot = "Fiche")
            }
            val replacement = original.first().copy(name = "Série remplacée", categoryId = "02", sortOrder = 500)
            store.replaceCatalog(kind, emptyList(), original + replacement, 10L)
            val revision = store.categoryRevision(kind).first()
            assertEquals(1L, revision)
            val list = store.openSeries(revision, "02", null)
            assertEquals(111, list.total)
            val first = list.page(null, 0)!!
            assertEquals((2..80 step 2).toList(), first.items.map { it.id })
            val second = list.page(MovieAnchor(80, 39), 1)!!
            assertEquals((82..160 step 2).toList(), second.items.map { it.id })
            val last = list.page(MovieAnchor(160, 79), 1)!!
            assertEquals(80, last.start)
            assertFalse(last.next)
            assertEquals(replacement.copy(plot = null), last.items.last())
            assertEquals(second, list.page(MovieAnchor(162, 80), -1))
            val restored = list.page(MovieAnchor(150, 0), 0)!!
            assertEquals(54, restored.start)
            assertEquals(150, restored.items[20].id)
            // A surviving ID in another category cannot become the anchor of this category.
            assertEquals(54, list.page(MovieAnchor(3, 74), 0)?.start)
            val favorites = store.openSeries(revision, null, setOf(1, 222, 42, 3))
            assertEquals(listOf(3, 42, 1), favorites.page(null, 0)!!.items.map { it.id })
            store.recordRefreshError(kind, "Hors ligne")
            assertEquals(revision, store.categoryRevision(kind).first())
            assertEquals(first, list.page(null, 0))
            store.replaceCatalog(kind, emptyList(), listOf(replacement), 10L)
            assertEquals(2L, store.categoryRevision(kind).first())
            assertNull(list.page(null, 0))
            assertEquals(listOf(replacement.copy(plot = null)), store.cachedSeriesPreview(80))
        }
    }

    @Test
    fun missingIndexKeepsGlobalPreviewAndTurnsOffCategoryPages() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            val series = item(42, "Série", MediaKind.Series)
            val movie = item(42, "Film")
            store.replaceCatalog(MediaKind.Movies, emptyList(), listOf(movie), 1L)
            store.replaceCatalog(MediaKind.Series, emptyList(), listOf(series), 1L)
            val sql = db.openHelper.writableDatabase
            sql.execSQL("DELETE FROM series_index")
            sql.execSQL("DELETE FROM movie_index")
            for (kind in MediaKind.entries) {
                assertEquals(0L, store.categoryRevision(kind).first())
                assertTrue(store.categoryPreview(kind, "fr", 8).isEmpty())
            }
            assertFalse(store.revisions.first().ready)
            assertEquals(listOf(series), store.cachedSeriesPreview(80))
            assertEquals(listOf(movie), store.cachedMoviePreview(80))
            store.prepareMovies()
            assertEquals(2L, store.categoryRevision(MediaKind.Movies).first())
        }
    }

    @Test
    fun seriesIndexFailureRollsBackContentsRevisionAndPreviews() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            val kind = MediaKind.Series
            val original = item(5, "Premier", kind)
            store.replaceCatalog(kind, emptyList(), listOf(original), 1L)
            db.openHelper.writableDatabase.execSQL(
                """CREATE TRIGGER stop_batch BEFORE INSERT ON series_index
                    BEGIN SELECT RAISE(ABORT, 'interrupted'); END""",
            )
            val failure = runCatching { store.replaceCatalog(kind, emptyList(), listOf(original.copy(id = 9)), 2L) }
            assertTrue(failure.exceptionOrNull() is SQLiteException)
            assertEquals(1L, store.categoryRevision(kind).first())
            assertEquals(listOf(original), store.categoryPreview(kind, "fr", 8))
            assertEquals(original, store.item(kind, 5))
            assertNull(store.item(kind, 9))
        }
    }

    @Test
    fun incompatibleMovieIndexRetriesAfterAnInterruptedBatchWithoutRewritingTheGuide() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            val movies = (1..300).map { id -> item(id, if (id == 300) "La traversée" else "Film $id") }
            store.replaceCatalog(MediaKind.Movies, emptyList(), movies, 120L)
            val dao = db.mediaCatalogDao()
            val old = dao.currentMetadata("movies")!!.copy(movieIndexFormat = MOVIE_INDEX_FORMAT + 1)
            dao.upsertMetadata(old)
            val sql = db.openHelper.writableDatabase
            sql.execSQL("UPDATE movie_index SET normalizedTitle = 'obsolete' WHERE id = 300")
            sql.execSQL(
                """CREATE TRIGGER stop_batch BEFORE INSERT ON movie_index WHEN NEW.id = 257
                    BEGIN SELECT RAISE(ABORT, 'interrupted'); END""",
            )
            sql.execSQL(
                """CREATE TRIGGER keep_guide BEFORE DELETE ON programme_titles
                    BEGIN SELECT RAISE(ABORT, 'unexpected guide rebuild'); END""",
            )

            assertTrue(runCatching { store.prepareMovies() }.exceptionOrNull() is SQLiteException)
            assertEquals(old, dao.currentMetadata("movies"))
            assertFalse(store.revisions.first().ready)
            assertEquals("La traversée", store.items(MediaKind.Movies).first().last().name)
            sql.execSQL("DROP TRIGGER stop_batch")
            store.prepareMovies()
            val restored = old.copy(revision = 2L, movieIndexFormat = MOVIE_INDEX_FORMAT)
            assertEquals(restored, dao.currentMetadata("movies"))
            val page = store.open(MovieScope(2, query = "traversee")).page(null, 0)
            assertEquals(listOf(300), page?.items?.map { it.id })
            assertEquals(300, store.open(MovieScope(2)).total)
        }
    }

    @Test
    fun readsAllTitleBatchesWithoutHydratingArtworkOrPlotsAndBoundsOldRows() = runBlocking {
        withDatabase { db ->
            val store = RoomMediaCatalogStore(db)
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
                genre = "é".repeat(129),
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
                assertEquals(if (title.id == movieFirst.id) "Aventure" else null, title.genre)
                assertNull(title.rating)
            }
            assertEquals((1..650).toList(), ids)
            assertEquals(listOf(series), store.items(MediaKind.Series).first())
            val lightCatalog = store.items(MediaKind.Movies).first()
            assertEquals(650, lightCatalog.size)
            assertEquals(movieFirst.copy(posterUrl = null, plot = null, rating = null), lightCatalog.first())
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
            val store = RoomMediaCatalogStore(db)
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
            val store = RoomMediaCatalogStore(db)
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
