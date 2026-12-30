package com.popcorn.live.ui.media

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBrowseOptionsTest {
    @Test
    fun openingDiscoveryShelfKeepsMatchingGenresBeyondTheEightPreviewCards() {
        val titles = (1..18).map {
            title(it, "Titre $it", "2020", when (it) {
                12 -> "Comédie / Famille"
                18 -> "Comedy"
                else -> "Drame"
            })
        }
        val shelf = MediaBrowseOptions(shelfGenres = listOf("comédie", "comed"))
        val index = MediaBrowseIndex(titles)
        assertEquals(setOf(12, 18), index.select(shelf, emptyMap(), null).filteredIds)
        assertEquals(18, index.select(MediaBrowseOptions(), emptyMap(), null).items.size)
    }

    @Test
    fun combinesGenreDecadeAndTimeWithoutGuessingUnprovidedDurations() {
        val titles = listOf(
            title(1, "Nuits électriques", "2024-12-29", "Policier / Drame"),
            title(2, "Rue obscure", "2023", "Drame, policier"),
            title(3, "Vice et vertu", "1921", "Drame"),
            title(4, "Clair de lune", "2022", "Policier"),
            title(5, "Vacances", "2023", "Comédie"),
        )
        val options = MediaBrowseOptions(
            order = MediaBrowseOrder.Recent, genre = "policier", decade = 2020, maximumMinutes = 90,
        )
        val result = MediaBrowseIndex(titles).select(
            options, durations = mapOf(1 to 5_400_000L, 3 to 3_900_000L, 4 to 5_400_001L, 5 to 2_400_000L),
            viewed = null,
        )
        assertEquals(listOf(1), result.items.map { it.id })
        assertEquals(setOf(1), result.filteredIds)
        assertEquals(listOf("Comédie", "Drame", "Policier"), result.facets.genres.values.toList())
        assertEquals(listOf(2020, 1920), result.facets.decades)
        assertFalse(result.facets.canFilterUnseen)
    }

    @Test
    fun makesAlphabeticalJumpsIntoTheDisplayedListWithoutCountingGroupedEditions() {
        val titles = listOf(
            title(1, "Le Phare"),
            title(2, "L’Éclipse"),
            title(3, "Éclipse - VFQ"),
            title(4, "Une Aurore"),
            title(5, "47 jours"),
        )
        val index = MediaBrowseIndex(titles)
        val result = index.select(MediaBrowseOptions(order = MediaBrowseOrder.Title), emptyMap(), null) { ordered ->
            ordered.filterNot { it.id == 3 }
        }
        assertEquals(listOf(5, 4, 2, 1), result.items.map { it.id })
        assertEquals(mapOf("#" to 0, "A" to 1, "E" to 2, "P" to 3), result.facets.letterPositions)
        assertNull(result.filteredIds)
        assertEquals(titles, index.select(MediaBrowseOptions(), emptyMap(), null).items)
    }

    @Test
    fun usesActualReleaseDatesAndPlacesUndatedTitlesLast() {
        val titles = listOf(
            title(1, "Le phare (2029)"),
            title(2, "La brume", "2024"),
            title(3, "L'écume", "2024-12-05"),
            title(4, "La côte", "2024-09-10"),
        )
        val result = MediaBrowseIndex(titles).select(MediaBrowseOptions(order = MediaBrowseOrder.Recent), emptyMap(), null)
        assertEquals(listOf(3, 4, 2, 1), result.items.map { it.id })
    }

    @Test
    fun showsKnownShorterTitlesFirstAndOnlyOffersMeaningfulTimeLimits() {
        val titles = (1..4).map { title(it, "Titre $it") }
        val durations = mapOf(2 to 3_900_000L, 3 to 3_500_000L, 4 to 6_200_000L)
        val result = MediaBrowseIndex(titles).select(MediaBrowseOptions(order = MediaBrowseOrder.Shortest), durations, null)
        assertEquals(listOf(3, 2, 4, 1), result.items.map { it.id })
        assertEquals(listOf(60, 75, 105), result.facets.timeChoices)
    }

    @Test
    fun offersAnEightyMinuteLimitWhenItIncludesMoreFilms() {
        val titles = (1..4).map { title(it, "Titre $it") }
        val index = MediaBrowseIndex(titles)
        val options = MediaBrowseOptions(order = MediaBrowseOrder.Shortest, maximumMinutes = 80)
        val durations = mapOf(1 to 4_800_000L, 2 to 4_500_000L, 3 to 4_800_001L)
        val result = index.select(options, durations, null)

        assertEquals(listOf(75, 80, 85), result.facets.timeChoices)
        assertEquals(listOf(2, 1), result.items.map { it.id })
        assertEquals(listOf(75, 85), index.select(options, durations - 1, null).facets.timeChoices)
    }

    @Test
    fun excludesOnlyKnownViewedSeriesAndKeepsProviderOrder() {
        val titles = (1..5).map { title(it, "Série $it").copy(kind = MediaKind.Series) }
        val result = MediaBrowseIndex(titles).select(MediaBrowseOptions(unseen = true), emptyMap(), setOf(1, 4))
        assertEquals(listOf(2, 3, 5), result.items.map { it.id })
        assertTrue(result.facets.canFilterUnseen)
    }

    @Test
    fun offersOnlyDistinctThresholdsAndCountsOtherActiveFilters() {
        val choices = listOf(20, 25, 30, 40, 45, 50, 60, 75, 80, 85, 90, 105, 120, 135, 150)
        val items = (choices + 180).map { title(it, "Titre $it", "2020", "Comédie") } +
            title(999, "Court", "2021", "Action")
        val durations = items.associate { it.id to it.id * 60_000L } + (999 to 1_200_000L)
        val result = MediaBrowseIndex(items).select(
            MediaBrowseOptions(genre = "comedie", maximumMinutes = 40), durations, null,
        )
        assertEquals(choices, result.facets.timeChoices)
        assertEquals(4, result.facets.timeCounts[40])
        assertEquals(16, result.facets.timeCounts[null])
        assertEquals(mapOf(null to 5, "comedie" to 4, "action" to 1), result.facets.genreCounts)
        assertEquals(listOf(20, 25, 30, 40), result.items.map { it.id })
        val one = MediaBrowseIndex(items.take(1)).select(MediaBrowseOptions(), durations, null)
        assertTrue(one.facets.timeChoices.isEmpty())
    }

    @Test
    fun mixedShelfDoesNotConfuseAFilmAndASeriesWithTheSameId() {
        val movie = title(1, "Film", "2024", "Drame")
        val series = movie.copy(kind = MediaKind.Series, name = "Série")
        val index = MediaBrowseIndex(listOf(movie, series))
        val durations = mapOf((MediaKind.Series to 1) to 1_500_000L, (MediaKind.Movies to 1) to 7_200_000L)
        val viewed = setOf(MediaKind.Movies to 1)
        val result = index.selectCollection(MediaBrowseOptions(unseen = true), durations, viewed)
        assertEquals(listOf(series), result.items)
        assertEquals(1, result.facets.timeCounts[25])
        assertEquals(2, result.facets.sourceCount)
        val byFormat = index.selectCollection(MediaBrowseOptions(format = MediaKind.Movies), durations, viewed)
        assertEquals(listOf(movie), byFormat.items)
        assertEquals(mapOf(null to 2, MediaKind.Series to 1, MediaKind.Movies to 1), byFormat.facets.formatCounts)
    }

    @Test
    fun groupedEditionsCountOnceAndNumericSortIsNatural() {
        val items = listOf(title(1, "Le Film 10", "2024", "Drame"), title(2, "Le Film 2", "2024", "Drame"))
        val versions = listOf(items.last(), items.last().copy(id = 3))
        val groups = versions.associate { it.id to versions }
        val selection = MediaBrowseIndex(items + versions.last(), groups)
            .select(MediaBrowseOptions(order = MediaBrowseOrder.Title), emptyMap(), null) { movieDiscoveryPosters(it, groups) }
        assertEquals(2, selection.facets.sourceCount)
        assertEquals(2, selection.facets.genreCounts["drame"])
        assertEquals(listOf(2, 1), selection.items.map { it.id })
    }

    @Test
    fun largeCatalogueFacetsStayAccurateBeyondTheThreePageReader() {
        val titles = List(78_793) { id ->
            title(id, "Titre $id", if (id % 4 == 0) "2012" else "2022", if (id % 2 == 0) "Drame" else "Comédie")
        }
        val index = MediaBrowseIndex(titles)
        val result = index.select(MediaBrowseOptions(genre = "drame", decade = 2010), emptyMap(), null)
        assertEquals(78_793, result.facets.sourceCount)
        assertEquals(39_397, result.facets.decadeCounts[null])
        assertEquals(19_699, result.items.size)
        assertEquals(78_792, result.items.last().id)
        assertEquals(19_698, result.facets.decadeCounts[2020])
    }

    private fun title(id: Int, name: String, date: String? = null, genre: String? = null) =
        MediaItem(id, MediaKind.Movies, name, "rail", null, null, genre, null, date, "mp4", id)
}
