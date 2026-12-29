package com.popcorn.live.catalog

import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.navigation.catalogDisplayTitle

private val parenthesizedYear = Regex("\\s+\\(((?:19|20)\\d{2})\\)$")

internal fun programmeTitleKey(displayTitle: String): String =
    CatalogSearchQuery.normalize(displayTitle.replace(parenthesizedYear, ""))

internal class ProgrammeMediaMatcher(programmeTitle: String) {
    private val displayTitle = catalogDisplayTitle(programmeTitle)
    private val title = programmeTitleKey(displayTitle)
    private val year = parenthesizedYear.find(displayTitle)?.groupValues?.get(1)
    private var movie: MediaItem? = null
    private var series: MediaItem? = null
    private var ambiguousSeries = false

    val hasTitle: Boolean get() = title.isNotEmpty()
    val match: MediaItem? get() = movie ?: series.takeUnless { ambiguousSeries }

    suspend fun search(store: MediaCatalogStore, kind: MediaKind) {
        val candidates = store.programmeCandidates(kind, title)
        if (candidates == null) store.scanTitles(kind, ::consider)
        else candidates.forEach(::consider)
    }

    fun matches(item: MediaItem): Boolean {
        if (!hasTitle) return false
        val itemTitle = mediaTitlePresentation(item.name, item.releaseDate).title
        val itemYear = catalogReleaseYear(item.releaseDate) ?: parenthesizedYear.find(itemTitle)?.groupValues?.get(1)
        return (year == null || itemYear == null || year == itemYear) &&
            programmeTitleKey(itemTitle) == title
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
