package com.popcorn.live.ui.home

import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.mediaLanguageCode
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.media.movieTitleWithoutYear
import com.popcorn.live.ui.media.movieYear
import com.popcorn.live.ui.navigation.catalogReleaseYear

// Same order as Première séance. All languages (and unknown settings) have no preference.
private val languages = listOf("FR", "EN", "ES", "DE", "IT")
private val countryLabels = setOf("BE", "CA", "CH", "UK", "US")

internal suspend fun MediaCatalogRepository.discoveryPreview(
    kind: MediaKind,
    language: Int,
    limit: Int = 80,
): List<MediaItem> {
    val size = limit.coerceIn(0, 80)
    if (size == 0) return emptyList()
    val preferred = languages.getOrNull(language)
    return sampledCards(kind, preferred) { titles, categories ->
        discoveryChoices(titles, categories, preferred, size).map { it.id }
    } ?: discoveryChoices(cachedPreview(kind, size), emptyMap(), preferred, size)
}

private data class Candidate(val item: MediaItem, val title: String, val year: String?, val priority: Int)

private fun discoveryChoices(
    titles: List<MediaItem>,
    categories: Map<String, List<String>>,
    preferred: String?,
    limit: Int,
): List<MediaItem> {
    val candidates = titles.sortedBy { it.sortOrder }.map { item ->
        val display = mediaTitlePresentation(item.name, item.releaseDate)
        // An explicit version overrides the directory, even when it only mentions subtitles.
        val labels = display.versionLabels.mapNotNull(::mediaLanguageCode).ifEmpty {
            if (display.versionLabels.any { it in countryLabels }) emptyList() else categories[item.categoryId].orEmpty()
        }
        val priority = when {
            preferred == null -> 0
            preferred in labels -> 2
            preferred == "FR" && "VOSTFR" in labels -> 1
            labels.any { it != "MULTI" && it != "VO" && it != "VOSTFR" } -> -1
            else -> 0
        }
        Candidate(
            item, display.movieTitleWithoutYear().lowercase(),
            catalogReleaseYear(item.releaseDate) ?: display.movieYear(), priority,
        )
    }.sortedByDescending { it.priority }
        .distinctBy { it.title to it.year }

    // Take one title per category per round. Keep the provider's order inside each category.
    return buildList {
        for (tier in candidates.groupBy { it.priority }.values) {
            val rows = tier.groupBy { it.item.categoryId }.values
            val remaining = limit - size
            for (round in 0 until minOf(remaining, rows.maxOf { it.size })) {
                for (row in rows) {
                    // Even a single unlabelled category must retain the distant windows.
                    val index = if (row.size > remaining) round * row.lastIndex / (remaining - 1).coerceAtLeast(1) else round
                    add(row.getOrNull(index)?.item ?: continue)
                    if (size == limit) return@buildList
                }
            }
        }
    }
}
