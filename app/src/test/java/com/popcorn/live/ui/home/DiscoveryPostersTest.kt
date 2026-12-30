package com.popcorn.live.ui.home

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryPostersTest {
    private fun title(id: Int, kind: MediaKind = MediaKind.Movies, image: String? = "$kind/$id") = HomeCard.Title(
        MediaItem(id, kind, "Titre $id", "catalog", image, null, null, null, null, null, id),
    )

    @Test
    fun rotatesAcrossShelvesAndWithinVisibleTitlesOnly() {
        val channel = HomeCard.Channel(LiveChannel(1, "TV", "1", "logo", "live", null, 0))
        val shelves = List(5) { index ->
            HomeShelf(
                "Rangée $index",
                listOf(HomeCard.Pairing, title(index), title(index + 10), channel, HomeCard.Browse),
                collection = listOf(title(index + 20)),
            )
        }
        fun picks(visit: Int) = discoveryPosters(shelves, emptyList(), visit) { true }.map { it.item.id }
        assertEquals(listOf(0, 1, 2, 3), picks(0))
        assertEquals(listOf(11, 12, 13, 14), picks(1))
        assertEquals(listOf(2, 3, 4, 0), picks(2))
        assertEquals(picks(1), picks(11))
    }

    @Test
    fun filtersBothColumnsByPosterAndMediaKeyWithoutConflatingMoviesAndSeries() {
        val right = title(1)
        val film = title(2)
        val series = title(2, MediaKind.Series)
        val cards = listOf(
            title(1, image = "other"), title(3, image = right.image),
            film, title(2, image = "variant"), title(4, image = film.image), series,
        )
        val left = discoveryPosters(listOf(HomeShelf("Mix", cards)), listOf(right), 0) { true }
        assertEquals(listOf(film, series), left)
    }

    @Test
    fun anOverlappingKeyCannotReserveAnImageForAnotherTitle() {
        val variant = title(1, image = "shared")
        val alternative = title(2, image = "shared")
        val shelves = listOf(HomeShelf("Mix", listOf(variant, alternative)))
        assertEquals(listOf(alternative), discoveryPosters(shelves, listOf(title(1)), 0) { true })
    }

    @Test
    fun keepsOneAvailableOverlapOnlyWhenThereIsNoAlternative() {
        val cards = listOf(title(1), title(2), title(3))
        val shelves = listOf(HomeShelf("Petit catalogue", cards))
        assertEquals(listOf(cards[1]), discoveryPosters(shelves, cards, 0) { it != cards.first().image })
        assertEquals(listOf(cards[2]), discoveryPosters(shelves, cards.take(2), 0) { true })
        assertTrue(discoveryPosters(shelves, cards, 0) { false }.isEmpty())
    }

    @Test
    fun tinyCatalogSharesItsPostersAcrossColumnsWithoutRepeatingAnImage() {
        val titles = listOf(title(1), title(2))
        val discovery = discoveryPosters(listOf(HomeShelf("Petit catalogue", titles)), titles, 0) { true }
        assertEquals(titles.take(1), discovery)
        assertEquals(titles.drop(1), cinemaPosters(titles, discovery))
        assertTrue(cinemaPosters(titles.take(1), discovery).isEmpty())
        assertEquals(titles, cinemaPosters(titles, null))
        assertTrue(cinemaPosters(listOf(title(3, image = " ${titles[0].image} ")), discovery).isEmpty())
    }

    @Test
    fun missingAndFailedPostersAreSkippedAndRetriesStayBounded() {
        val empty = HomeShelf("Vide", listOf(HomeCard.Browse, title(1, image = null), title(2, image = "  ")))
        assertTrue(discoveryPosters(emptyList(), emptyList(), 0) { error("No shelf") }.isEmpty())
        assertTrue(discoveryPosters(listOf(empty), emptyList(), 0) { error("No image") }.isEmpty())
        val shelves = List(8) { row -> HomeShelf("Rangée $row", List(8) { title(row * 8 + it) }) }
        val checked = mutableListOf<String?>()
        val left = discoveryPosters(shelves + shelves, emptyList(), 0) {
            checked.add(it)
            false
        }
        assertTrue(left.isEmpty())
        assertEquals(16, checked.size)
        assertEquals(checked.distinct(), checked)
    }

    @Test
    fun bothPosterColumnsUseTheSameShapesWithSeparateFocusTargets() {
        val shapes = listOf(listOf(1), listOf(1), listOf(1, 1), listOf(1, 2), listOf(2, 2))
        for (count in 0..4) {
            val layout = HomeNavigation(4, count, true, count)
            val left = layout.columns.first()
            val right = layout.columns.last()
            assertEquals(shapes[count], left.map { it.size })
            assertEquals(shapes[count], right.map { it.size })
            assertEquals(discoveryTargets.take(count.coerceAtLeast(1)), left.flatten())
            assertEquals(posters.take(count.coerceAtLeast(1)), right.flatten())
            assertTrue(left.flatten().all { it.column == 0 })
            assertEquals(left.first().first(), layout.move(HomeTarget.Discover, 0, 1, 0))
            for (cell in left.first()) assertEquals(HomeTarget.Discover, layout.move(cell, 0, -1, 0))
            for (cell in left.last()) assertNull(layout.move(cell, 0, 1, 0))
            for ((row, cells) in left.withIndex()) {
                val neighbor = layout.columns[1][row].first()
                assertEquals(cells.last(), layout.move(neighbor, -1, 0, 1))
                assertEquals(neighbor, layout.move(cells.last(), 1, 0, 0))
            }
        }
    }

    @Test
    fun restoresTheLeftColumnWhenTheSelectionShrinksOrTheTicketReturns() {
        val grid = HomeNavigation(0, 2, false, 4)
        val bottomRight = discoveryTargets.last()
        assertEquals(bottomRight, grid.move(discoveryTargets[1], 0, 1, 0))
        assertEquals(discoveryTargets[1], grid.move(bottomRight, 0, -1, 0))
        assertEquals(HomeTarget.Broadcast, grid.move(bottomRight, 1, 0, 0))
        assertEquals(discoveryTargets.first(), HomeNavigation(0, 2, false, 0).resolve(bottomRight))
        val mystery = HomeNavigation(0, 2, false)
        assertEquals(HomeTarget.Ticket, mystery.resolve(bottomRight))
        assertEquals(HomeTarget.Mood, mystery.move(HomeTarget.Ticket, 0, 1, 0))
        assertEquals(HomeTarget.Shuffle, mystery.move(HomeTarget.Mood, 1, 0, 0))
        assertEquals(discoveryTargets.first(), grid.resolve(HomeTarget.Mood))
    }
}
