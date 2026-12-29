package com.popcorn.live.ui.media

import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.ui.navigation.catalogReleaseYear
import java.time.LocalDate

enum class MediaBrowseOrder(val label: String) {
    Provider("Ordre du catalogue"),
    Title("Titre A–Z"),
    Recent("Sorties récentes"),
    Shortest("Les plus courts"),
}

data class MediaBrowseOptions(
    val order: MediaBrowseOrder = MediaBrowseOrder.Provider,
    val genre: String? = null,
    val decade: Int? = null,
    val maximumMinutes: Int? = null,
    val unseen: Boolean = false,
    // Genre labels are provider-specific. Keep every alias of the selected discovery shelf.
    val shelfGenres: List<String> = emptyList(),
) {
    internal val filterCount: Int
        get() = listOf(genre != null, decade != null, maximumMinutes != null, unseen, shelfGenres.isNotEmpty()).count { it }
}

data class MediaBrowseFacets(
    val genres: Map<String, String> = emptyMap(),
    val decades: List<Int> = emptyList(),
    val timeChoices: List<Int> = emptyList(),
    val canFilterUnseen: Boolean = false,
    val letterPositions: Map<String, Int> = emptyMap(),
    val durationById: Map<Int, Long> = emptyMap(),
)

internal data class MediaBrowseSelection(
    val items: List<MediaItem>,
    val facets: MediaBrowseFacets,
    val filteredIds: Set<Int>?,
)

internal class MediaBrowseIndex(items: List<MediaItem>) {
    private val titles = items.map(::MediaBrowseEntry)
    private val genres = buildMap<String, String> {
        for (entry in titles) {
            for ((code, label) in entry.genres) {
                if (code !in this) put(code, label)
            }
        }
    }.toList().sortedBy { it.first }.toMap()
    private val decades = titles.mapNotNull { it.decade }.distinct().sortedDescending()

    fun select(
        options: MediaBrowseOptions,
        durations: Map<Int, Long>,
        viewed: Set<Int>?,
        posters: (List<MediaItem>) -> List<MediaItem> = { it },
    ): MediaBrowseSelection {
        val knownDurations = titles.mapNotNull { entry ->
            durations[entry.item.id]?.let { entry.item.id to it }
        }.toMap()
        val included = titles.filter { entry ->
            (options.shelfGenres.isEmpty() || options.shelfGenres.any {
                entry.item.genre?.contains(it, ignoreCase = true) == true
            }) &&
                (options.genre == null || options.genre in entry.genres) &&
                (options.decade == null || options.decade == entry.decade) &&
                (options.maximumMinutes == null ||
                    (knownDurations[entry.item.id]?.let { it <= options.maximumMinutes * MILLIS_PER_MINUTE } == true)) &&
                (!options.unseen || viewed == null || entry.item.id !in viewed)
        }
        val ordered = when (options.order) {
            MediaBrowseOrder.Provider -> included
            MediaBrowseOrder.Title -> included.sortedWith(compareBy<MediaBrowseEntry> { it.sortTitle.isBlank() }.thenBy { it.sortTitle })
            MediaBrowseOrder.Recent -> included.sortedWith(compareByDescending<MediaBrowseEntry> { it.releaseDay })
            MediaBrowseOrder.Shortest -> included.sortedWith(compareBy { knownDurations[it.item.id] ?: Long.MAX_VALUE })
        }
        val displayed = posters(ordered.map { it.item })
        val letters = if (options.order == MediaBrowseOrder.Title) buildMap {
            var next = 0
            for (entry in ordered) {
                if (displayed.getOrNull(next)?.id != entry.item.id) continue
                val letter = entry.sortTitle.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"
                if (letter !in this) put(letter, next)
                next++
            }
        } else emptyMap()
        return MediaBrowseSelection(
            items = displayed,
            facets = MediaBrowseFacets(
                genres = genres,
                decades = decades,
                timeChoices = availableTimes(knownDurations.values),
                canFilterUnseen = viewed != null,
                letterPositions = letters,
                durationById = knownDurations,
            ),
            filteredIds = if (options.filterCount > 0) included.mapTo(mutableSetOf()) { it.item.id } else null,
        )
    }

    private fun availableTimes(durations: Collection<Long>): List<Int> {
        val sorted = durations.sorted()
        var end = 0
        return TIME_CHOICES.filter { minutes ->
            val start = end
            while (end < sorted.size && sorted[end] <= minutes * MILLIS_PER_MINUTE) end++
            end > start
        }
    }
}

private data class MediaBrowseEntry(val item: MediaItem) {
    val sortTitle by lazy(LazyThreadSafetyMode.NONE) {
        CatalogSearchQuery.normalize(mediaTitlePresentation(item.name, item.releaseDate).title.replace(LEADING_ARTICLE, ""))
    }
    private val year = catalogReleaseYear(item.releaseDate)?.toIntOrNull()
    val decade = year?.let { it - it % 10 }
    val releaseDay = year?.let {
        val startOfYear = LocalDate.of(it, 1, 1)
        val fullDate = item.releaseDate?.let { date -> ISO_DATE.find(date)?.value }
        (fullDate?.let { date -> runCatching { LocalDate.parse(date) }.getOrNull() } ?: startOfYear).toEpochDay()
    }
    val genres = item.genre.orEmpty().split(GENRE_SEPARATOR).mapNotNull { value ->
        val label = value.trim()
        CatalogSearchQuery.normalize(label).takeIf { it.isNotBlank() }?.let { it to label }
    }.toMap()
}

private val LEADING_ARTICLE = Regex("^(?:(?:les?|la|une?|des)\\s+|l[’'])", RegexOption.IGNORE_CASE)
private val GENRE_SEPARATOR = Regex("[,;/|]")
private val ISO_DATE = Regex("""^(?:19|20)\d{2}-\d{2}-\d{2}""")
private val TIME_CHOICES = listOf(30, 45, 60, 75, 80, 90, 105, 120, 150, 180)
private const val MILLIS_PER_MINUTE = 60_000L
