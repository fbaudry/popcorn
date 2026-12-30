package com.popcorn.live.ui.home

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeImagesTest {
    private val url = "https://example.test/a.jpg"
    private val other = "https://example.test/b.jpg"

    @Test
    fun onlyWebImagesAreEligibleAndFailuresAreScopedToOneHome() {
        val images = HomeImages()
        for (invalid in listOf(null, "", "   ", "null", "https://", "ftp://example.test/a", "file:///x")) {
            assertNull(images.available(invalid))
        }
        assertEquals(url, images.available(" $url "))
        images.reject(url)
        assertNull(images.available(url))
        assertEquals(url, HomeImages().available(url))
    }

    @Test
    fun aFallbackLogoKeepsTheOriginalStationAndMissingLogosAreSkipped() {
        val station = LiveChannel(4, "Station", "1", url, "live", null, 1)
        val missing = station.copy(streamId = 7, streamIcon = null)
        val variant = station.copy(streamId = 8, streamIcon = other)
        val sources = mapOf(4 to listOf(LiveChannelVariant(variant, "HD")))
        val images = HomeImages()
        val channels = listOf(station, missing)
        assertEquals(HomeStation(station, url), images.stations(channels, sources).single())
        images.reject(url)
        assertEquals(HomeStation(station, other), images.stations(channels, sources).single())
        images.reject(other)
        assertTrue(images.stations(channels, sources).isEmpty())
    }

    @Test
    fun replacementAndPreviewKeepTheFullCollectionIncludingTitlesWithoutArtwork() {
        val cards = listOf(null, " ", url, "bad", other).mapIndexed { i, image ->
            HomeCard.Title(MediaItem(i, MediaKind.Movies, "Titre $i", "1", image, null, null, null, null, null, i))
        }
        val shelf = HomeShelf("Films", cards, collection = cards)
        val images = HomeImages()
        images.reject(url)
        assertEquals(listOf(cards.last()), images.preview(shelf, 0))
        assertEquals(listOf(cards.last()), cards.illustrated().mosaic(0, null, images.failed))
        assertEquals(listOf(cards.last()), cards.illustrated().mosaic(0, cards.last(), images.failed))
        assertEquals(cards, shelf.collection)
        images.reject(other)
        assertTrue(images.preview(shelf, 0).isEmpty())
        assertTrue(cards.illustrated().mosaic(0, null, images.failed).isEmpty())
    }

    @Test
    fun aFailedHostDoesNotDrainTheWholePreviewAndTheNextVisitCanRotatePastIt() {
        val cards = (1..24).map {
            HomeCard.Title(MediaItem(it, MediaKind.Movies, "Titre $it", "1", "https://example.test/$it.jpg",
                null, null, null, null, null, it))
        }
        val failed = cards.take(10).mapNotNull { it.image }.toSet()
        assertTrue(cards.mosaic(0, null, failed).isEmpty())
        assertEquals(listOf(cards[12]), cards.mosaic(4, null, failed))
    }
}
