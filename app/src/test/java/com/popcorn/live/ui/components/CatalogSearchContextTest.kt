package com.popcorn.live.ui.components

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SearchCatalogResult
import com.popcorn.live.ui.home.Mood
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSearchContextTest {
    @Test
    fun ranksAcrossKindsAndDoesNotConfuseSameProviderId() {
        val movie = media(MediaKind.Movies, "Éclipse")
        val series = media(MediaKind.Series, "Éclipse rouge")
        val channel = ContextualSearchMatch.Live(channel("Sciences et éclipse"))
        val result = mergeContextualMatches("eclipse", listOf(
            SearchCatalogResult(listOf(channel)),
            SearchCatalogResult(listOf(series, movie, movie)),
        ))
        assertEquals(listOf(movie, series, channel), result.items)
        assertFalse(result.isApproximate)
    }

    @Test
    fun exactMatchesTakePrecedenceAndUsableResultsSurviveAnotherSourceFailure() {
        val movie = media(MediaKind.Movies, "Éclipse")
        val series = media(MediaKind.Series, "Ellipse")
        val failure = SearchCatalogResult<ContextualSearchMatch>(emptyList(), readFailed = true)
        val close = SearchCatalogResult(listOf<ContextualSearchMatch>(series), isApproximate = true)
        val exact = mergeContextualMatches("eclipse", listOf(failure, close, SearchCatalogResult(listOf(movie))))
        assertEquals(listOf(movie), exact.items)
        assertFalse(exact.isApproximate)
        assertTrue(exact.readFailed)
        val approximate = mergeContextualMatches("eclipse", listOf(failure, close))
        assertEquals(listOf(series), approximate.items)
        assertTrue(approximate.isApproximate)
    }

    @Test
    fun everywhereCombinesFiveLiveHitsWithSeriesAndMoviesAfterRetry() = runBlocking {
        val channels = (1..3).map { channel("Cinéma $it").copy(streamId = it) }
        val guide = LiveProgrammeGuide(1, listOf(programme("Ciné club", 100, 150), programme("Cinéma du soir", 150, 200)))
        val programmes = programmeSearchEntries(channels, mapOf(1 to guide), now = 100L)
        val live = flowOf(SearchCatalogResult(channels)).liveSearchMatches("cin", programmes)
        val movie = media(MediaKind.Movies, "Ciné film")
        val series = media(MediaKind.Series, "Ciné série")
        val movies = MutableStateFlow(SearchCatalogResult<ContextualSearchMatch>(emptyList(), readFailed = true))
        val sources = listOf(live, movies, flowOf(SearchCatalogResult<ContextualSearchMatch>(listOf(series))))
        val (partial, complete) = withTimeout(5_000) {
            mergeContextualSearchResults("cin", sources).onEach {
                movies.value = SearchCatalogResult(listOf(movie))
            }.take(2).toList()
        }
        assertTrue(partial.readFailed)
        assertEquals(6, partial.items.size)
        assertTrue(series in partial.items)
        assertFalse(complete.readFailed)
        assertEquals(7, complete.items.size)
        assertTrue(complete.items.containsAll(listOf(movie, series) + programmes))
    }

    @Test
    fun indexesOnlyCurrentAndNextProgrammeFromExistingGuideWindows() {
        val station = channel("Canal")
        val past = programme("Terminé", 50, 100)
        val live = programme("En cours", 100, 150)
        val next = programme("À suivre", 150, 200)
        val later = programme("Plus tard", 200, 300)
        val guide = LiveProgrammeGuide(station.streamId, listOf(past, live, next, later))
        val guides = mapOf(station.streamId to guide)
        val matches = programmeSearchEntries(listOf(station, station), guides, now = 100L)
        assertEquals(listOf(live, next), matches.map { it.programme })
        assertEquals(2, matches.map { it.key }.distinct().size)
        val afterTransition = programmeSearchEntries(listOf(station), guides, now = 150L)
        assertEquals(listOf(next, later), afterTransition.map { it.programme })
        assertEquals(matches.last().key, afterTransition.first().key)
    }

    @Test
    fun mixedFilteredShelfIntersectsTheSourceByKindAndId() = runTest {
        val movie = media(MediaKind.Movies, "Le départ")
        val series = media(MediaKind.Series, "Les arrivées")
        val outside = movie.item.copy(id = 3, name = "Le retour")
        val rows = flowOf(SearchCatalogResult(listOf(movie.item, series.item, outside)))
        val source = setOf(MediaKind.Movies to 1, MediaKind.Series to 1)
        val section: (MediaItem) -> Boolean = { (it.kind to it.id) in source }
        assertEquals(listOf(movie, series), rows.mediaSearchMatches(section).first().items)
        assertEquals(listOf(movie), rows.mediaSearchMatches(section) { it.kind == MediaKind.Movies }.first().items)
        assertEquals("Films", searchScopeName(ContextualSearchScope.Section, CatalogSearchKind.Movies, "", false, true))
        assertEquals("Rubrique", searchScopeName(ContextualSearchScope.Section, CatalogSearchKind.Movies, "", false, false))
        assertEquals("Direct", searchScopeName(ContextualSearchScope.Section, CatalogSearchKind.Live, "", true, false))
    }

    @Test
    fun mixedShelfIncludesTitlesBeyondTheEightCardsAndExcludesOtherGenres() = runTest {
        val movies = (1..15).map { id ->
            MediaItem(id, MediaKind.Movies, "Paris $id", "1", null, null, if (id == 15) "Comédie" else "Drame", null, null, null, id)
        }
        val series = movies.last().copy(kind = MediaKind.Series)
        val results = listOf(movies, listOf(series)).map {
            flowOf(SearchCatalogResult(it)).mediaSearchMatches(Mood.Laugh::matches).first()
        }
        val found = mergeContextualMatches("Paris", results)
        assertEquals(listOf("movies:15", "series:15"), found.items.map { it.key })
    }

    private fun media(kind: MediaKind, name: String): ContextualSearchMatch.Media =
        ContextualSearchMatch.Media(MediaItem(1, kind, name, "rail", null, null, null, null, null, null, 0))

    private fun channel(name: String) = LiveChannel(1, name, "chaine", null, "live", null, 0)

    private fun programme(title: String, start: Long, end: Long) =
        LiveProgramme(title, title, null, start, end)
}
