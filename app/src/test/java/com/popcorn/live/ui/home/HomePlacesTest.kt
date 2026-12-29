package com.popcorn.live.ui.home

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePlacesTest {
    private val movies = (1..15).map { id ->
        HomeCard.Title(MediaItem(id, MediaKind.Movies, "Titre $id", "1", null, null, "Aventure", null, null, null, id))
    }
    private val series = movies.map { HomeCard.Title(it.item.copy(kind = MediaKind.Series)) }
    private val media = HomeMedia(movies, series)
    private val shelves = homeShelves(false, media, emptyList(), Mood.Any, null)

    @Test
    fun rememberEachHorizontalWindowEvenWhenARowIsInserted() {
        val places = HomePlaces()
        places.select(shelves[1], 6)
        places.select(shelves[0], 8)
        assertEquals(3, places.position(shelves[1]).left)
        assertEquals(6, places.position(shelves[1]).column)
        assertEquals(5, places.position(shelves[0]).left)
        val moved = listOf(shelves.last()) + shelves
        assertEquals(1, places.row(moved))
        places.select(shelves[1], 5)
        assertEquals(3, places.position(shelves[1]).left)
        places.select(shelves[1], 1)
        assertEquals(1, places.position(shelves[1]).left)
        assertEquals(8, places.position(shelves[0]).column)
    }

    @Test
    fun restoreByIdentityAndClampBothAxesWhenDataShrink() {
        val places = HomePlaces()
        places.select(shelves[1], 6)
        val reordered = shelves[1].copy(cards = movies.reversed())
        assertEquals(8, places.position(reordered).column)
        val shrunk = shelves[1].copy(cards = movies.take(2))
        assertEquals(ShelfPosition(movies[1].key, 1, 0), places.position(shrunk))
        assertEquals(0, places.row(listOf(shelves[0])))
        assertEquals(0, firstVisibleShelf(0, 1))
        assertEquals(0, firstVisibleShelf(1, 2))
        assertEquals(4, firstVisibleShelf(5, 6))
    }

    @Test
    fun curatedCollectionsKeepKindsAndOrderWithoutLimitingTheGlobalCatalog() {
        val all = shelves.first()
        assertEquals(30, all.collection.size)
        assertEquals(media.mixed, all.collection)
        assertEquals(listOf(movies[0], series[0], movies[2], series[2]), miniatures(all.collection))
        assertTrue(shelves[1].collection.isEmpty())
        assertTrue(shelves[2].collection.isEmpty())
        assertEquals(listOf(movies[0], movies[1], movies[4], movies[5]), miniatures(shelves[1].doorwayCards))
        assertEquals(shelves[1].section.title, shelves[1].doorwayCaption)
        assertEquals(all.collection, all.doorwayCards)
        assertTrue(shelves.last().doorwayCards.isEmpty())
        val duo = homeShelves(true, media, emptyList(), Mood.Any, null).first()
        assertTrue(duo.discover)
        assertEquals(movies, duo.collection)
        assertEquals(movies.take(3), miniatures(movies.take(3)))
    }

    @Test
    fun previewIsProportionalAndConfinedToTheCentralTile() {
        val bounds = homePreviewBounds(1280, 720)
        assertEquals(640f, bounds.center.x, .1f)
        assertEquals(416f, bounds.width, .2f)
        assertEquals(137f, bounds.top, .2f)
        assertEquals(379.6f, bounds.bottom, .2f)
        assertEquals(bounds.width * 1.5f, homePreviewBounds(1920, 1080).width, .1f)
    }
}
