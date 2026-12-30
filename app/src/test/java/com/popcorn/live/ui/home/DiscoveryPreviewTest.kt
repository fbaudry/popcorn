package com.popcorn.live.ui.home

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.cache.PopcornMediaDatabase
import com.popcorn.live.cache.RoomMediaCatalogStore
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.onboarding.Premiere
import com.popcorn.live.ui.onboarding.forViewer
import com.popcorn.live.xtream.XtreamApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DiscoveryPreviewTest {
    @Test
    fun frenchProfileEscapesSpanishHeadWithoutChangingCatalogueOrder() = withDatabase { _, store, repository ->
        val kind = MediaKind.Movies
        val titles = (1..500).map { id ->
            if (id <= 300) title(kind, id, "|ES| Titre $id", "unique")
            else title(kind, id, "|FR| Titre $id", if (id <= 400) "01" else "1")
        }
        store.replaceCatalog(kind, emptyList(), titles, 1)
        val original = store.cachedMoviePreview(80)
        assertTrue(original.size == 80 && original.all { it.categoryId == "unique" })
        val selected = repository.discoveryPreview(kind, 0)
        assertEquals(80, selected.distinctBy { it.id }.size)
        assertTrue(selected.all { it.id > 300 && it.plot == null && it.posterUrl == "image-${it.id}" })
        assertEquals(listOf("01", "1", "01", "1"), selected.take(4).map { it.categoryId })
        val sample = HomeMedia(movies = selected.map { HomeCard.Title(it) })
        val ranked = sample.forViewer(Premiere(), emptyMap())
        assertEquals(listOf("01", "1", "01", "1"), ranked.movies.take(4).map { it.item.categoryId })
        assertEquals(selected, repository.discoveryPreview(kind, 0, 1000))
        assertTrue(repository.discoveryPreview(kind, 2).all { it.id <= 300 })
        assertEquals(original, store.cachedMoviePreview(80))
    }

    @Test
    fun tinySeriesCategoryBetweenWindowsUsesBoundOpaqueIdAndRejectsConflictingTitle() = withDatabase { _, store, repository ->
        val kind = MediaKind.Series
        val key = "cat:'?/%01"
        val titles = (1..1000).map { id ->
            when (id) {
                99 -> title(kind, id, "|DE| Étranger", key)
                100 -> title(kind, id, "Rare", key)
                else -> title(kind, id, "|ES| Série $id", "autre")
            }
        }
        store.replaceCatalog(kind, listOf(MediaCategory(key, "[VF] Série", kind, 2)), titles, 1)
        assertEquals(100, repository.discoveryPreview(kind, 0, 1).single().id)
        assertTrue(repository.discoveryPreview(kind, 5).none { it.id == 100 })
    }

    @Test
    fun subtitlesAndMultiDoNotInheritFrenchAndAnEditionAppearsOnlyOnce() = withDatabase { db, store, repository ->
        val kind = MediaKind.Movies
        val titles = listOf(
            title(kind, 1, "|ES| Doubles", "f"),
            title(kind, 2, "|MULTI| Options", "f"),
            title(kind, 3, "|VOSTFR| Sous-titres", "f"),
            title(kind, 4, "Doubles - VFQ", "sans nom"),
            title(kind, 5, "Inconnu", ""),
            title(kind, 6, "|ES| Autre", "f"),
            title(kind, 7, "Doubles (1980)", "f"),
            title(kind, 8, "|CA| Région", "f"),
        )
        val labels = listOf(MediaCategory("f", "|FR| Cinéma", kind, 1), MediaCategory("sans nom", "", kind, 2))
        store.replaceCatalog(kind, labels, titles, 1)
        assertEquals(listOf(4, 7, 3, 2, 5, 8, 6), repository.discoveryPreview(kind, 0).map { it.id })
        assertEquals(1, repository.discoveryPreview(kind, 2, 1).single().id)
        assertTrue(repository.discoveryPreview(kind, 0, 0).isEmpty())
        assertTrue(repository.discoveryPreview(MediaKind.Series, 0).isEmpty())
        db.openHelper.writableDatabase.execSQL("DELETE FROM movie_index")
        assertEquals(4, repository.discoveryPreview(kind, 0).first().id)
    }

    @Test
    fun samplesBothEndsWithoutMetadataAndDiscardsChangedRevision() = withDatabase { db, store, repository ->
        val kind = MediaKind.Series
        val entries = (1..1000).map { id -> title(kind, id, "Série $id", "") }
        store.replaceCatalog(kind, emptyList(), entries, 1)
        assertEquals(listOf(1, 1000), repository.discoveryPreview(kind, 5, 2).map { it.id })
        var scanned = 0
        val stale = store.sampledCards(kind, null) { titles, _ ->
            scanned = titles.size
            assertTrue(titles.all { it.posterUrl == null && it.plot == null })
            db.openHelper.writableDatabase.execSQL("UPDATE media_metadata SET revision = revision + 1")
            titles.map { it.id }
        }
        assertEquals(128, scanned)
        assertNull(stale)
    }

    private fun title(kind: MediaKind, id: Int, name: String, category: String) =
        MediaItem(id, kind, name, category, "image-$id", "Synopsis", null, null, null, null, id)

    private fun withDatabase(block: suspend (PopcornMediaDatabase, RoomMediaCatalogStore, MediaCatalogRepository) -> Unit) =
        runBlocking(Dispatchers.IO) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val db = Room.inMemoryDatabaseBuilder(context, PopcornMediaDatabase::class.java).build()
            try {
                val store = RoomMediaCatalogStore(db)
                block(db, store, MediaCatalogRepository(Offline, store))
            } finally {
                db.close()
            }
        }

    private object Offline : XtreamApi {
        override suspend fun account() = throw AssertionError()
        override suspend fun liveCategories() = throw AssertionError()
        override suspend fun liveStreams(categoryId: String?) = throw AssertionError()
        override suspend fun vodCategories() = throw AssertionError()
        override suspend fun vodStreams(categoryId: String?) = throw AssertionError()
        override suspend fun vodInfo(vodId: Int) = throw AssertionError()
        override suspend fun seriesCategories() = throw AssertionError()
        override suspend fun series(categoryId: String?) = throw AssertionError()
        override suspend fun seriesInfo(seriesId: Int) = throw AssertionError()
    }
}
