package com.popcorn.live.catalog

import com.popcorn.live.ui.media.MediaTitlePresentation
import com.popcorn.live.ui.media.bareTitleYear
import com.popcorn.live.ui.media.mediaLanguageCode
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.media.titleYear
import com.popcorn.live.ui.navigation.catalogLanguageLabels
import com.popcorn.live.ui.navigation.catalogReleaseYear

internal class MovieIndexBuilder(categories: List<MediaCategory>) {
    private val categoryLanguages = categories.associate {
        it.id to catalogLanguageLabels(it.name).mapNotNull(::mediaLanguageCode)
    }
    private val editions = MovieEditionIndex()

    fun add(movie: MediaItem, title: MediaTitlePresentation = mediaTitlePresentation(movie.name, movie.releaseDate)): List<String> {
        editions.add(movie, title)
        return title.versionLabels.mapNotNull(::mediaLanguageCode)
            .ifEmpty { categoryLanguages[movie.categoryId].orEmpty() }.distinct()
    }

    fun groups() = editions.groups()
}

// The catalog has a stream ID per entry, but no reliable ID shared by every
// edition. This index only links menu choices. It never changes the stream ID.
private class MovieEditionIndex {
    private data class Entry(
        val id: Int,
        val labels: List<String>,
        val year: String?,
        val explicitYear: Boolean,
    )

    private val firstByTitle = HashMap<String, Entry>()
    private val alternatives = HashMap<Int, MutableList<Entry>>()

    fun add(movie: MediaItem, presentation: MediaTitlePresentation) {
        val date = catalogReleaseYear(movie.releaseDate)
        val title = presentation.title
        val suffix = when {
            date != null -> null
            title.endsWith(')') -> titleYear.find(title)
            title.lastOrNull()?.isDigit() == true -> bareTitleYear.find(title)
            else -> null
        }
        val key = title.removeSuffix(suffix?.value.orEmpty()).lowercase()
        val year = date ?: suffix?.groupValues?.get(1)
        val entry = Entry(movie.id, presentation.versionLabels, year, date != null || suffix?.value?.endsWith(')') == true)
        val first = firstByTitle[key]
        if (first == null) firstByTitle[key] = entry
        else alternatives.getOrPut(first.id) { mutableListOf(first) }.add(entry)
    }

    fun groups(): Sequence<List<Int>> = sequence {
        for (entries in alternatives.values) {
            // A number like 2049 in a title is insufficient on its own. If
            // several release years exist, an undated entry stays independent.
            val years = entries.mapNotNull { it.year }.distinct()
            for (year in years) {
                val matches = entries.filter { it.year == year || (it.year == null && years.size == 1) }
                if (matches.none { it.explicitYear } || matches.all { it.labels == matches.first().labels }) continue
                // Put unlabelled homonyms in their own section, keeping their stream IDs.
                yield(matches.sortedBy { it.labels.isEmpty() }.map { it.id })
            }
        }
    }
}
