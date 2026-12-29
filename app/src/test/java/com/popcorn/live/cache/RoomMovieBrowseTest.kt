package com.popcorn.live.cache

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.ui.media.MediaBrowseIndex
import com.popcorn.live.ui.media.MediaBrowseOptions
import com.popcorn.live.ui.media.MediaBrowseOrder
import com.popcorn.live.ui.media.movieDiscoveryPosters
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
class RoomMovieBrowseTest {
    @Test
    fun ribbonUsesExistingKeysWithoutChangingEditionMenusOrCrossingRevisions() = runBlocking(Dispatchers.IO) {
        val db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext, PopcornMediaDatabase::class.java,
        ).build()
        try {
            val store = RoomMediaCatalogStore(db)
            val item = MediaItem(
                1, MediaKind.Movies, "Le Phare (2024) - VFF", "a", "poster", "synopsis",
                "Drame", "7", "2024", "mp4", 1,
            )
            val entries = listOf(
                item,
                item.copy(id = 2, name = "Le Phare (2024) - VFQ", categoryId = "b", sortOrder = 2),
                item.copy(id = 3, name = "Une Éclipse", genre = "é".repeat(150), sortOrder = 3),
            )
            store.replaceCatalog(MediaKind.Movies, emptyList(), entries, 100L)
            val all = MovieScope(1, groupEditions = true)
            assertEquals(2, store.open(all).total)
            assertEquals(3, store.open(MovieScope(1)).total)
            assertEquals(1, store.open(all.copy(category = "b", language = "FR")).total)
            assertEquals(1, store.open(all.copy(ids = setOf(1, 2))).total)
            val data = checkNotNull(store.browseSnapshot(all))
            assertEquals(listOf(1, 2, 3), data.items.map { it.id })
            assertTrue(data.items.all { it.posterUrl == null && it.plot == null })
            assertEquals("Drame", data.items.first().genre)
            assertNull(data.items.last().genre)
            assertEquals("le phare", data.titleKeys[1])
            val result = MediaBrowseIndex(data.items, data.versions, data.titleKeys)
                .select(MediaBrowseOptions(order = MediaBrowseOrder.Title), emptyMap(), null) {
                    movieDiscoveryPosters(it, data.versions)
                }
            assertEquals(listOf(3, 1), result.items.map { it.id })
            assertEquals(mapOf("E" to 0, "P" to 1), result.facets.letterPositions)
            val french = checkNotNull(store.browseSnapshot(all.copy(category = "b", language = "FR")))
            assertEquals(listOf(2), french.items.map { it.id })
            assertEquals(listOf(1, 2), french.versions.getValue(2).map { it.id })
            val favorites = checkNotNull(store.browseSnapshot(MovieScope(1, ids = setOf(1, 2))))
            assertEquals(listOf(1, 2), favorites.items.map { it.id })
            assertTrue(favorites.versions.isEmpty())
            store.replaceCatalog(MediaKind.Movies, emptyList(), listOf(item), 100L)
            assertNull(store.browseSnapshot(all))
            assertEquals(1, store.browseSnapshot(all.copy(revision = 2))?.items?.size)
        } finally {
            db.close()
        }
    }
}
