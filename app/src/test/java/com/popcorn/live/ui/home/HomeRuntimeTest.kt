package com.popcorn.live.ui.home

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRuntimeTest {
    private fun title(id: Int, kind: MediaKind, duration: Long? = null) =
        HomeCard.Title(MediaItem(id, kind, "Titre $id", "1", null, null, null, null, null, null, id), duration)

    private val movie = title(1, MediaKind.Movies)
    private val series = title(1, MediaKind.Series)

    private val episode = HomeCard.Resume(PlaybackProgress(
        LibraryItemKind.Series, "801", "1", "Titre 1 · S02 E03 · Revoir", null, null,
        5 * MINUTE_MS, 24 * MINUTE_MS, 0,
    ))

    @Test
    fun unknownDurationNeverCreatesAnEndTimeOrAShortSelection() {
        val media = HomeMedia(listOf(movie), listOf(series))
        assertNull(movie.ticketTiming(0).second)
        assertTrue(media.underMinutes(MediaKind.Movies, 90, emptyList()).isEmpty())
        assertTrue(media.underMinutes(MediaKind.Series, 30, emptyList()).isEmpty())
        assertTrue(homeShelves(true, media, emptyList(), Mood.Any, null).none { it.title.contains("min maxi") })
    }

    @Test
    fun ticketUsesFirstEpisodeAndMovieSeparatelyEvenForMatchingIds() {
        val media = HomeMedia(listOf(movie), listOf(series)).withTicketRuntimes(
            mapOf(movie.key to 90 * MINUTE_MS, series.key to 30 * MINUTE_MS), emptyList(),
        )
        val shelves = homeShelves(true, media, emptyList(), Mood.Any, null)
        assertEquals(media.movies, shelves.single { it.title == "Des films en 90 min maxi" }.collection)
        assertEquals(media.series, shelves.single { it.title == "Un épisode en 30 min maxi" }.collection)
        assertEquals("Film · 1 h 30 min", media.movies.first().ticketTiming(0).first)
        assertEquals("Épisode 1 · 30 min", media.series.first().ticketTiming(0).first)
        assertEquals("Fin à ${programmeClockLabel(30 * MINUTE_MS)}", media.series.first().ticketTiming(0).second)
    }

    @Test
    fun laterEpisodeCanResumeButItsRuntimeDoesNotBelongToThePilot() {
        val media = HomeMedia(listOf(movie), listOf(series)).withTicketRuntimes(emptyMap(), listOf(episode))
        assertNull(media.series.first().durationMillis)
        assertEquals(listOf(episode), media.underMinutes(MediaKind.Series, 30, listOf(episode)))
        assertEquals("S02 E03 · 24 min", episode.ticketTiming(0).first)
        assertEquals("Fin à ${programmeClockLabel(19 * MINUTE_MS)}", episode.ticketTiming(0).second)
        val invalid = episode.copy(progress = episode.progress.copy(durationMillis = MINUTE_MS))
        assertNull(invalid.runtime())
    }

    @Test
    fun shortRangesHaveNoGapAndExcludeJustOverThirtyOrNinety() {
        val durations = listOf(0L, 25 * MINUTE_MS, 25 * MINUTE_MS + 1, 28 * MINUTE_MS,
            28 * MINUTE_MS + 1, 30 * MINUTE_MS, 30 * MINUTE_MS + 1)
        val media = HomeMedia(
            listOf(movie.copy(durationMillis = 90 * MINUTE_MS + 1)),
            durations.mapIndexed { i, ms -> title(i, MediaKind.Series, ms) },
        )
        val shelves = homeShelves(true, media, emptyList(), Mood.Short, null)
        assertEquals(listOf(1, 2, 2), shelves.take(3).map { it.collection.size })
        assertEquals(media.series.subList(1, 6), shelves.take(3).flatMap { it.collection })
        assertTrue(media.underMinutes(MediaKind.Movies, 90, emptyList()).isEmpty())
    }

    @Test
    fun moodNavigationNeverEscapesTheEmbeddedPicker() {
        assertEquals(1, nextMood(0, 1, 0, false))
        assertEquals(1, nextMood(1, 1, 0, false))
        assertEquals(3, nextMood(1, 0, 1, false))
        assertEquals(4, nextMood(3, 0, 1, false))
        assertEquals(2, nextMood(4, 0, -1, false))
        assertEquals(3, nextMood(2, 1, 0, true))
        assertEquals(4, nextMood(2, 0, 1, true))
    }
}
