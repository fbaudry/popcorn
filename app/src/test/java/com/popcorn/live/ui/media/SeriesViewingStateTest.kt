package com.popcorn.live.ui.media

import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesViewingStateTest {
    private val first = episode("a", 1, 1)
    private val second = episode("b", 1, 2)
    private val nextSeason = episode("c", 2, 1)
    private val episodes = listOf(nextSeason, second, first)

    @Test fun startsWithFirstEpisodeAndOrdersSeasons() {
        val state = viewing()
        assertEquals(listOf(1, 2), state.seasons)
        assertEquals(listOf(first, second, nextSeason), state.episodes)
        assertEquals(first, state.primaryEpisode)
        assertEquals("Commencer S01 E01", state.primaryAction)
        assertEquals(listOf(first, second), state.visibleEpisodes)
    }

    @Test fun continuesAtFirstUnwatchedEpisodeAcrossSeasons() {
        val state = viewing(watched = setOf("a", "b", "unrelated"))
        assertEquals(nextSeason, state.primaryEpisode)
        assertEquals(2, state.selectedSeason)
        assertEquals(2, state.watchedCount)
        assertEquals("Continuer S02 E01", state.primaryAction)
    }

    @Test fun resumesMostRecentExistingEpisodeForThisSeries() {
        val state = viewing(progress = listOf(
            progress("a", 20), progress("b", 10), progress("missing", 100),
            progress("c", 200).copy(parentId = "other"),
        ), watched = setOf("a"))
        assertEquals(first, state.primaryEpisode)
        assertEquals("Reprendre S01 E01", state.primaryAction)
        assertEquals(setOf("a", "b"), state.progressByEpisodeId.keys)
    }

    @Test fun explicitlySelectedSeasonSurvivesProgressUpdates() {
        val state = viewing(progress = listOf(progress("a", 10)), season = 2)
        assertEquals(first, state.primaryEpisode)
        assertEquals(2, state.selectedSeason)
        assertEquals(listOf(nextSeason), state.visibleEpisodes)
        assertEquals(1, viewing(season = 99).selectedSeason)
    }

    @Test fun completedSeriesCanBeRewatchedAndEmptySeriesHasNoAction() {
        val state = viewing(watched = setOf("a", "b", "c"))
        assertTrue(state.allWatched)
        assertEquals("Revoir S01 E01", state.primaryAction)
        val empty = seriesViewingState(42, emptyList(), emptyList(), emptySet(), null)
        assertNull(empty.primaryEpisode)
        assertFalse(empty.allWatched)
    }

    @Test fun specialsAndDuplicateIdsAreHandled() {
        val special = episode("special", 0, 1)
        val state = seriesViewingState(42, episodes + special + first, emptyList(), emptySet(), null)
        assertEquals(special, state.primaryEpisode)
        assertEquals(4, state.episodes.size)
        assertEquals("Spéciaux", seasonLabel(0))
    }

    @Test fun removesProviderLanguageSeriesAndEpisodePrefixes() {
        assertEquals("Le départ", episodeDisplayTitle("Une histoire (2025)",
            first.copy(title = "|FR| Une histoire - S01E01 - Le départ")))
        assertEquals("Épisode 1", episodeDisplayTitle("Une histoire (2025)",
            first.copy(title = "[FR] Une histoire (2025) - S01E01")))
        assertEquals("Le départ", episodeDisplayTitle("Une histoire", first.copy(title = "Le départ")))
        assertEquals("Une histoireuse", episodeDisplayTitle("Une histoire", first.copy(title = "Une histoireuse")))
    }

    @Test fun shortResumePositionsRemainMeaningful() {
        assertEquals("45 s", playbackTimeLabel(45_000L))
        assertEquals("2 min", playbackTimeLabel(120_000L))
        assertEquals("1 h 5 min", playbackTimeLabel(3_900_000L))
        assertEquals("0 s", playbackTimeLabel(-1L))
    }

    @Test fun episodeFocusUsesIdentityAfterReorderingAndKeepsPositionWhenMissing() {
        val replacement = episode("d", 1, 3)
        assertEquals(0, episodeFocusIndex(listOf(second, first), "a", setOf("b"), "b", 1))
        assertEquals(1, episodeFocusIndex(listOf(first, replacement), "a", emptySet(), "b", 1))
        assertEquals(0, episodeFocusIndex(listOf(first), "a", emptySet(), "b", 1))
    }

    @Test fun episodeFocusUsesResumeThenUnwatchedWithinSelectedSeason() {
        assertEquals(1, episodeFocusIndex(listOf(first, second), "b", emptySet(), null, 0))
        assertEquals(1, episodeFocusIndex(listOf(first, second), "c", setOf("a"), null, 0))
        assertEquals(0, episodeFocusIndex(listOf(first, second), "c", setOf("a", "b"), null, 0))
        assertEquals(-1, episodeFocusIndex(emptyList(), "a", emptySet(), null, 0))
    }

    private fun viewing(
        watched: Set<String> = emptySet(), progress: List<PlaybackProgress> = emptyList(), season: Int? = null,
    ) = seriesViewingState(42, episodes, progress, watched, season)

    private fun episode(id: String, season: Int, number: Int) = SeriesEpisode(id, "Épisode $number", season, number, "mp4")
    private fun progress(id: String, updated: Long) = PlaybackProgress(
        LibraryItemKind.Series, id, "42", "Une histoire", null, "mp4", 90_000, 2_400_000, updated,
    )
}
