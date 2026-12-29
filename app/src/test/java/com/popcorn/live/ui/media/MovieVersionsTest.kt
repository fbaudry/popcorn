package com.popcorn.live.ui.media

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovieVersionsTest {
    @Test
    fun versionMenuStartsAtTheLatestResumeAndReturnsToTheExactEdition() {
        val quebec = MediaItem(9, MediaKind.Movies, "Voyage VFQ", "films", null, null, null, null, null, null, 0)
        val france = quebec.copy(id = 18, name = "Voyage VFF", sortOrder = 1)
        val versions = listOf(quebec, france)
        val old = PlaybackProgress(LibraryItemKind.Movies, "9", null, "Voyage VFQ", null, null, 60_000L, 0L, 20L)
        val recent = old.copy(itemId = "18", title = "Voyage VFF", positionMillis = 2_520_000L, updatedAtMillis = 45L)
        val progress = mapOf("9" to old, "18" to recent)

        assertEquals(0, movieVersionIndex(versions, emptyMap(), selectedId = null))
        assertEquals(1, movieVersionIndex(versions, progress, selectedId = null))
        assertEquals(0, movieVersionIndex(versions, progress, selectedId = 9))
        assertEquals(recent, france.movieResume(recent))
        assertNull(quebec.movieResume(recent))
        assertNull(france.movieResume(recent.copy(kind = LibraryItemKind.Series)))
        assertNull(france.movieResume(recent.copy(positionMillis = 0L)))
    }

    @Test
    fun positionAloneSurvivesShortOrInconsistentDurations() {
        val resume = PlaybackProgress(LibraryItemKind.Movies, "18", null, "Voyage", null, null, 2_520_000L, 0L, 45L)

        assertNull(movieRuntimeMillis(null, 116_000L))
        assertNull(movieRuntimeMillis(resume, 117_000L))
        assertNull(movieRuntimeMillis(resume, 2_000_000L))
        assertEquals(6_960_000L, movieRuntimeMillis(resume, 6_960_000L))
        assertEquals(6_980_000L, movieRuntimeMillis(resume.copy(durationMillis = 6_980_000L), 6_960_000L))
    }

    @Test
    fun movieTimesKeepSecondsForShortResumesAndOmitRedundantUnitsForHours() {
        assertEquals("42 s", movieTimeLabel(42_000L))
        assertEquals("42 min", movieTimeLabel(2_520_000L))
        assertEquals("1 h", movieTimeLabel(3_600_000L))
        assertEquals("1 h 06", movieTimeLabel(3_960_000L))
        assertEquals("1 h 56", movieTimeLabel(6_960_000L))
    }

    @Test
    fun genericFrenchOrMultipleDubsNeverPromiseASpecificRegion() {
        assertEquals("Français (France)", movieDubLabel(listOf("FR", "MULTI", "VFF")))
        assertEquals("Français (Québec)", movieDubLabel(listOf("FR", "VFQ")))
        assertNull(movieDubLabel(listOf("FR", "VF")))
        assertNull(movieDubLabel(listOf("VFF", "VFQ")))
        assertNull(movieDeclaration(emptyList()))
        assertEquals("Catalogue · FR · MULTI", movieDeclaration(listOf("FR", "MULTI")))
        assertEquals("Catalogue · VFF · VFQ", movieDeclaration(listOf("VFF", "VFQ")))
    }
}
