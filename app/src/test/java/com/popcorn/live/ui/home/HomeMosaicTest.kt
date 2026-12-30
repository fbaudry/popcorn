package com.popcorn.live.ui.home

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.navigation.AppSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMosaicTest {
    private fun title(id: Int, genre: String? = null, kind: MediaKind = MediaKind.Movies) = HomeCard.Title(
        MediaItem(id, kind, "Titre $id", "catalog", "https://example.test/$id.jpg", null, genre, null, null, null, id),
    )

    @Test
    fun lastSourceAndRecentStationsLeadWithoutHeadersOrDuplicateQualities() {
        val channels = (1..7).map { LiveChannel(it, "Station $it", "1", null, "live", null, it) }
        val group = channels.take(2).map { LiveChannelVariant(it, "HD") }
        val heading = channels[2].copy(name = "▬▬ TV ▬▬")
        val stations = homeStations(
            channels[1], listOf(2, 6, 1, 1000), listOf(heading) + channels,
            mapOf(1 to group, 2 to group),
        )
        assertEquals(listOf(2, 6, 3, 4), stations.map { it.streamId })
        assertTrue(homeStations(heading, emptyList(), listOf(heading), emptyMap()).isEmpty())
    }

    @Test
    fun rotatingLayoutsKeepMysteryHiddenAndUseOnlyAvailableTitles() {
        val media = HomeMedia((1..8).map { title(it) }, listOf(title(9, kind = MediaKind.Series)))
        val ticket = media.movies.first()
        val picks = (0..7).map { media.mixed.mosaic(it, ticket, emptySet()) }
        assertEquals(listOf(2, 3, 4, 2, 1, 3, 2, 4), picks.map { it.size })
        assertTrue(picks.all { it.distinct() == it && ticket !in it })
        assertTrue(picks.flatten().any { it.item.kind == MediaKind.Series })
        assertTrue(HomeMedia().mixed.mosaic(0, null, emptySet()).isEmpty())
        assertEquals(1, listOf(ticket).mosaic(2, ticket, emptySet()).size)
    }

    @Test
    fun galleryTracksTheFocusedColumnAndDropsStaleCaptionsWhenArtworkChanges() {
        val left = (1..4).map { title(it) }
        val right = (5..8).map { title(it) }
        for (size in 0..4) {
            val discovery = left.take(size)
            val cinema = right.take(size)
            for (i in posters.indices) {
                assertEquals(discovery.getOrNull(i)?.takeIf { size >= 3 },
                    gallerySelection(discoveryTargets[i], discovery, cinema))
                assertEquals(cinema.getOrNull(i)?.takeIf { size >= 3 },
                    gallerySelection(posters[i], discovery, cinema))
            }
        }
        for (target in HomeTarget.entries - posters - discoveryTargets) {
            assertNull(gallerySelection(target, left, right))
        }
        assertNull(gallerySelection(HomeTarget.Discovery1, null, right))
        assertEquals(right[2], gallerySelection(HomeTarget.Film2, null, right.drop(1)))
    }

    @Test
    fun twoMoodsPreferAnIntersectionBeforeTryingEitherAndFallback() {
        val drama = title(1, "Drame")
        val comedy = title(2, "Comédie")
        val match = title(3, "Comedy, Adventure")
        val choices = listOf(drama, comedy, match)
        assertEquals(listOf(match), choices.suggestions(Mood.Laugh, Mood.Escape))
        assertEquals(listOf(comedy, match), choices.suggestions(Mood.Laugh, Mood.Thrill))
        assertEquals(listOf(drama), choices.suggestions(Mood.Feel))
        assertEquals(choices, choices.suggestions(Mood.Thrill))
        assertEquals(choices, choices.suggestions(Mood.Any))
    }

    @Test
    fun shelvesLimitCardsAndKeepBothCatalogsReachableEvenWhenEmpty() {
        val media = HomeMedia((0..25).map { title(it, "Action") }, listOf(title(45, kind = MediaKind.Series)))
        val shelves = homeShelves(true, media, emptyList(), Mood.Any, null)
        assertEquals(HomeCard.Pairing, shelves.first().cards.first())
        assertEquals(10, shelves.first().cards.size)
        assertTrue(shelves.drop(1).dropLast(1).all { it.cards.size <= 9 && it.cards.last() is HomeCard.More })
        val series = shelves.single { it.title == "Séries du moment" }
        assertEquals(HomeCard.More(AppSection.Series), series.cards.last())
        val fallback = homeShelves(false, HomeMedia(), emptyList(), Mood.Any, null).single().cards
        assertEquals(listOf(HomeCard.More(AppSection.Movies), HomeCard.More(AppSection.Series), HomeCard.Browse), fallback)
    }

    @Test
    fun allDpadLayoutsAreReachableAndEveryColumnOpensDownwards() {
        for (tv in 0..4) for (count in 0..4) for (profile in listOf(false, true)) {
            val layout = HomeNavigation(tv, count, profile)
            val expected = (layout.columns.flatten().flatten() + headings + layout.tools).toSet()
            val found = mutableSetOf(HomeTarget.Broadcast)
            do {
                val before = found.toList()
                for (target in before) for (step in listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)) {
                    layout.move(target, step.first, step.second, 1)?.let(found::add)
                }
            } while (found.size != before.size)
            assertEquals(expected, found)
            for (column in layout.columns) for (cell in column.last()) assertNull(layout.move(cell, 0, 1, 1))
            for (id in HomeTarget.entries) assertTrue(layout.resolve(id) in expected)
        }
    }

    @Test
    fun headerReturnsToTheSameColumnAndTheThirdPosterDoesNotOverlapTheFirst() {
        val layout = HomeNavigation(4, 3, true)
        assertEquals(HomeTarget.Cinema, layout.move(HomeTarget.Search, 0, 1, 2))
        assertEquals(HomeTarget.Film3, layout.move(HomeTarget.Film2, 1, 0, 2))
        assertEquals(HomeTarget.Film, layout.move(HomeTarget.Film3, 0, -1, 2))
        assertEquals(HomeTarget.Fourth, layout.move(HomeTarget.Film2, -1, 0, 2))
    }
}
