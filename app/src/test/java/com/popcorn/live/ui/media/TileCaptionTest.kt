package com.popcorn.live.ui.media

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test

class TileCaptionTest {
    private val movie = MediaItem(
        id = 1, kind = MediaKind.Movies, name = "Le phare", categoryId = "FR",
        posterUrl = null, plot = null, genre = null, rating = null,
        releaseDate = null, containerExtension = null, sortOrder = 0,
    )
    private val series = movie.copy(kind = MediaKind.Series)

    @Test
    fun galleryShowsTheTypeFirstKnownGenreAndReleaseYearEvenWhenTheTitleDisagrees() {
        val film = movie.copy(name = "Le phare (2022)", genre = "N/A | ADVENTURE / Action", releaseDate = "2026-03-12")
        val show = series.copy(name = "|FR| Le phare (2020) UHD VF", genre = "comédia", releaseDate = "?")
        assertEquals("Film · Aventure · 2026", galleryCaption(film))
        assertEquals("Série · Comédie · 2020", galleryCaption(show))
    }

    @Test
    fun galleryOmitsUnknownFieldsWithoutRepeatingTheTypeOrGuessingFromTitleDigits() {
        assertEquals("Film", galleryCaption(movie))
        assertEquals("Série", galleryCaption(series.copy(name = "Le phare 2049", genre = "VF | 4K")))
        assertEquals("Film · 2007", galleryCaption(movie.copy(name = "Le phare (2007")))
        assertEquals("Série · SF", galleryCaption(series.copy(genre = "Science-fiction")))
    }

    @Test
    fun prefersTheFirstKnownGenreAndMovieRuntimeOverTheYear() {
        val item = movie.copy(genre = "Thriller, Action / Comédie", releaseDate = "2025-01-30")
        assertEquals("Thriller · 1 h 48", tileCaption(item, 108 * 60_000L))
        assertEquals("Thriller · 1 h 05", tileCaption(item, 65 * 60_000L))
        assertEquals("Film · 2 h", tileCaption(movie, 120 * 60_000L))
        assertEquals("Film · 40 min", tileCaption(movie, 40 * 60_000L))
    }

    @Test
    fun ignoresUnreliableRuntimesAndPrefersTheReleaseDateToAConflictingTitle() {
        val item = movie.copy(name = "Le phare (2022)", genre = "COMEDY", releaseDate = "12/05/2025")
        for (duration in listOf(null, -1L, 0L, 119_999L, Long.MAX_VALUE)) {
            assertEquals("Comédie · 2025", tileCaption(item, duration))
        }
    }

    @Test
    fun recoversOnlyAnExplicitTitleYearWhenTheDateIsMissingOrInvalid() {
        assertEquals("Film · 2025", tileCaption(movie.copy(name = "|FR| Le phare (2025) UHD VF")))
        assertEquals("Série · 2023", tileCaption(series.copy(name = "Le phare (2023)", releaseDate = "?")))
        assertEquals("Film", tileCaption(movie.copy(name = "Le phare 2049")))
        assertEquals("Film", tileCaption(movie.copy(name = "1984")))
    }

    @Test
    fun neverPresentsOneEpisodeAsTheDurationOfAWholeSeries() {
        val item = series.copy(genre = "Drama", releaseDate = "2023")
        assertEquals("Ép. 1 · 42 min", tileCaption(item, 42 * 60_000L))
        assertEquals("Drame · 2023", tileCaption(item, 42_000L))
        assertEquals("Série", tileCaption(series))
    }

    @Test
    fun keepsLongOrMixedFieldsShortAndNeverEchoesArbitraryText() {
        val item = movie.copy(releaseDate = "2025")
        assertEquals("SF · 2025", tileCaption(item.copy(genre = "Science-fiction & Fantastique")))
        assertEquals("Docu · 2025", tileCaption(item.copy(genre = "N/A; DOCUMENTARY | Histoire")))
        assertEquals("Comédie · 2025", tileCaption(item.copy(genre = "  \n / comédia; drama")))
        assertEquals("Western", tileCaption(movie.copy(genre = "Western / Action")))
        assertEquals("Film · 2025", tileCaption(item.copy(genre = "inconnu ".repeat(100))))
        assertEquals("Film", tileCaption(movie.copy(genre = "VF | 4K | https://example.invalid/path")))
    }

    @Test
    fun keepsSignificantDigitsAndOnlyRemovesConfirmedSuffixesFromTheHeading() {
        assertEquals("Le phare", "Le phare (2007".tileHeading(null))
        assertEquals("Film · 2007", tileCaption(movie.copy(name = "Le phare (2007")))
        assertEquals("Le phare", "Le phare 1994 SD".tileHeading("1994-06-02"))
        assertEquals("Le phare 1994 SD", "Le phare 1994 SD".tileHeading("2001"))
        assertEquals("Le phare 2049", "Le phare 2049".tileHeading("2017"))
        assertEquals("1984", "1984".tileHeading(null))
    }
}
