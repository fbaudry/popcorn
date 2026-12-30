package com.popcorn.live.ui.media

import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.onboarding.premiereGenreLabels

/** For series, only pass a known runtime for the first episode. */
internal fun tileCaption(item: MediaItem, durationMillis: Long? = null): String {
    val runtime = movieRuntimeMillis(null, durationMillis)
        ?.takeIf { it < 24 * 60 * 60_000L }
        ?.let(::movieTimeLabel)
    val series = item.kind == MediaKind.Series
    if (series && runtime != null) return "Ép. 1 · $runtime"

    val label = item.genre?.tileGenre() ?: if (series) "Série" else "Film"
    val detail = runtime ?: catalogReleaseYear(item.releaseDate) ?: mediaTitlePresentation(item.name, null).tileYear()
    return if (detail == null) label else "$label · $detail"
}

internal fun galleryCaption(item: MediaItem): String {
    val type = if (item.kind == MediaKind.Series) "Série" else "Film"
    val year = catalogReleaseYear(item.releaseDate) ?: mediaTitlePresentation(item.name, null).tileYear()
    return listOfNotNull(type, item.genre?.tileGenre(), year).joinToString(" · ")
}

// Preserve the provider's genre order, but never display arbitrary catalogue text.
private fun String.tileGenre(): String? =
    splitToSequence(',', ';', '/', '|', '·', '&', '\n').firstNotNullOfOrNull { part ->
        val key = CatalogSearchQuery.normalize(part)
        when (val genre = premiereGenreLabels(key, exact = false).firstOrNull()) {
            "Science-fiction" -> "SF"
            "Documentaires" -> "Docu"
            "Divertissement" -> null
            null -> when (key) {
                "western" -> "Western"
                "guerre", "war" -> "Guerre"
                "mystere" -> "Mystère"
                "biographie", "biography", "biopic" -> "Biographie"
                else -> null
            }
            else -> genre
        }
    }

private val unfinishedYear = Regex("""\s+\(((?:19|20)\d{2})$""")
private val qualityAfterYear = Regex("""\s+((?:19|20)\d{2})\s+SD$""")

private fun MediaTitlePresentation.tileYear() =
    movieYear() ?: unfinishedYear.find(title)?.groupValues?.get(1)

internal fun String.tileHeading(release: String?): String {
    val year = catalogReleaseYear(release)
    val noYear = titleYear.replace(this, "").replace(unfinishedYear, "")
    val quality = qualityAfterYear.find(noYear)
    return if (quality != null && quality.groupValues[1] == year) {
        noYear.substring(0, quality.range.first).trim().ifEmpty { this }
    } else noYear.trim().ifEmpty { this }
}
