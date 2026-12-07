package com.popcorn.live.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgrammeMediaMatcherTest {
    @Test
    fun findsUniqueTitlesInBothCachedCatalogs() {
        val movie = item(1, MediaKind.Movies, "|FR| L'Été des ombres (2019) HD")
        val series = item(1, MediaKind.Series, "[VF] Au bord du monde")
        val catalogue = listOf(movie, series)

        assertEquals(movie, match("L’ete des ombres", catalogue))
        assertEquals(series, match("Au bord du monde", catalogue))
        assertNull(match("L’été des ombres 2", catalogue))
        assertNull(match("L’été des ombres (2020)", catalogue))
    }

    @Test
    fun choosesTheFirstFilmInCatalogueOrderAfterFilteringByProgrammeYear() {
        val series = item(1, MediaKind.Series, "Minuit (2026)")
        val original = item(1, MediaKind.Movies, "Minuit (1995)")
        val remake = item(2, MediaKind.Movies, "|FR| Minuit (2025)")
        val otherVersion = item(3, MediaKind.Movies, "|VO| Minuit (2025)")
        val catalogue = listOf(series, otherVersion, remake, original)

        assertEquals(original, match("Minuit", catalogue))
        assertEquals(remake, match("Minuit (2025)", catalogue))
        assertEquals(series, match("Minuit (2026)", catalogue))
        assertNull(match("Minuit (2000)", catalogue))
    }

    @Test
    fun offersASeriesOnlyWhenThereIsOneMatchAndNoMatchingFilm() {
        val original = item(1, MediaKind.Series, "Minuit (1995)")
        val remake = item(2, MediaKind.Series, "Minuit (2025)")
        val catalogue = listOf(original, remake)

        assertNull(match("Minuit", catalogue))
        assertEquals(remake, match("Minuit (2025)", catalogue))
    }

    private fun match(title: String, items: List<MediaItem>): MediaItem? =
        ProgrammeMediaMatcher(title).also { matcher -> items.forEach(matcher::consider) }.match

    private fun item(id: Int, kind: MediaKind, name: String) =
        MediaItem(id, kind, name, "1", null, null, null, null, null, null, id)
}
