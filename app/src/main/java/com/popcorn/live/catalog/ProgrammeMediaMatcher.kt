package com.popcorn.live.catalog

import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.navigation.catalogDisplayTitle

private val parenthesizedYear = Regex("\\s+\\(((?:19|20)\\d{2})\\)$")

internal fun catalogTitleAndYear(name: String, releaseDate: String?): Pair<String, String?> {
    val year = catalogReleaseYear(releaseDate)
    val title = mediaTitlePresentation(name, releaseDate).title
    val yearSuffix = parenthesizedYear.find(title)
    return title.removeSuffix(yearSuffix?.value.orEmpty()).trim() to (year ?: yearSuffix?.groupValues?.get(1))
}

internal class ProgrammeMediaMatcher(programmeTitle: String) {
    private val displayTitle = catalogDisplayTitle(programmeTitle)
    private val suffix = parenthesizedYear.find(displayTitle)
    private val title = CatalogSearchQuery.normalize(displayTitle.removeSuffix(suffix?.value.orEmpty()))
    private val year = suffix?.groupValues?.get(1)
    private var movie: MediaItem? = null
    private var series: MediaItem? = null
    private var ambiguousSeries = false

    val hasTitle: Boolean get() = title.isNotEmpty()
    val match: MediaItem? get() = movie ?: series.takeUnless { ambiguousSeries }

    fun matches(item: MediaItem): Boolean {
        if (!hasTitle) return false
        val (itemTitle, itemYear) = catalogTitleAndYear(item.name, item.releaseDate)
        return (year == null || itemYear == null || year == itemYear) &&
            CatalogSearchQuery.normalize(itemTitle) == title
    }

    fun consider(item: MediaItem) {
        if (!matches(item)) return
        when (item.kind) {
            MediaKind.Movies -> {
                val current = movie
                if (current == null || mediaCatalogOrder.compare(item, current) < 0) movie = item
            }
            MediaKind.Series -> {
                val current = series
                if (current == null) series = item
                else if (current.id != item.id) ambiguousSeries = true
            }
        }
    }
}
