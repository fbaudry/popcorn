package com.popcorn.live.ui.media

import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.navigation.catalogReleaseYear
import java.time.LocalDate

enum class MediaBrowseOrder(val label: String) {
    Provider("Ordre du rail"),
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
    val format: MediaKind? = null,
) {
    internal val filterCount: Int
        get() = listOf(genre != null, decade != null, maximumMinutes != null, unseen, shelfGenres.isNotEmpty(), format != null).count { it }
}

data class MediaBrowseFacets(
    val genres: Map<String, String> = emptyMap(),
    val decades: List<Int> = emptyList(),
    val timeChoices: List<Int> = emptyList(),
    val canFilterUnseen: Boolean = false,
    val letterPositions: Map<String, Int> = emptyMap(),
    val durationById: Map<Int, Long> = emptyMap(),
    val formats: Set<MediaKind> = emptySet(),
    val formatCounts: Map<MediaKind?, Int> = emptyMap(),
    val genreCounts: Map<String?, Int> = emptyMap(),
    val decadeCounts: Map<Int?, Int> = emptyMap(),
    val timeCounts: Map<Int?, Int> = emptyMap(),
    val sourceCount: Int = 0,
    val hasDurations: Boolean = durationById.isNotEmpty(),
)

internal data class MediaBrowseSelection(
    val items: List<MediaItem>,
    val facets: MediaBrowseFacets,
    val filteredIds: Set<Int>?,
)

internal class MediaBrowseIndex(
    items: List<MediaItem>,
    versions: Map<Int, List<MediaItem>> = emptyMap(),
    titleKeys: Map<Int, String> = emptyMap(),
) {
    private val titles: List<MediaBrowseEntry>
    private val genres: Map<String, String>
    private val decades: List<Int>
    private val formats: Set<MediaKind>
    private val sourceCount: Int

    init {
        // Large catalogues repeat a small vocabulary. Normalize each provider label only once.
        val labels = sortedMapOf<String, String>()
        val parsed = mutableMapOf<String, List<String>>()
        val years = sortedSetOf<Int>(reverseOrder())
        val kinds = mutableSetOf<MediaKind>()
        val groups = mutableSetOf<Int>()
        var count = 0
        titles = items.map { item ->
            val group = versions[item.id]?.firstOrNull()?.id
            if (group == null || groups.add(group)) count++
            kinds += item.kind
            val keys = parsed.getOrPut(item.genre.orEmpty()) {
                item.genre.orEmpty().split(GENRE_SEPARATOR).mapNotNull { value ->
                    val label = value.trim()
                    val code = CatalogSearchQuery.normalize(label).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    labels.putIfAbsent(code, label)
                    code
                }.distinct()
            }
            MediaBrowseEntry(item, keys, group, titleKeys[item.id]).also { entry -> entry.decade?.let(years::add) }
        }
        genres = labels
        decades = years.toList()
        formats = kinds
        sourceCount = count
    }

    fun select(
        options: MediaBrowseOptions,
        durations: Map<Int, Long>,
        viewed: Set<Int>?,
        posters: (List<MediaItem>) -> List<MediaItem> = { it },
    ): MediaBrowseSelection = project(
        options, { durations[it.id] }, viewed?.let { seen -> { item -> item.id in seen } }, posters,
    )

    fun selectCollection(
        options: MediaBrowseOptions,
        durations: Map<Pair<MediaKind, Int>, Long>,
        viewed: Set<Pair<MediaKind, Int>>,
    ): MediaBrowseSelection = project(
        options, { durations[it.kind to it.id] }, { (it.kind to it.id) in viewed }, { it },
    )

    private fun project(
        options: MediaBrowseOptions,
        duration: (MediaItem) -> Long?,
        viewed: ((MediaItem) -> Boolean)?,
        posters: (List<MediaItem>) -> List<MediaItem>,
    ): MediaBrowseSelection {
        val knownDurations = mutableMapOf<Int, Long>()
        val byFormat = FacetCounts<MediaKind>()
        val byGenre = FacetCounts<String>()
        val byDecade = FacetCounts<Int>()
        val byTime = FacetCounts<Int>()
        var hasUnseen = false
        var hasViewed = false
        val included = titles.filter { entry ->
            val item = entry.item
            if (options.shelfGenres.isNotEmpty() && options.shelfGenres.none {
                    item.genre?.contains(it, ignoreCase = true) == true
                }
            ) return@filter false
            val millis = duration(item)
            if (millis != null) knownDurations[item.id] = millis
            val format = options.format == null || item.kind == options.format
            val genre = options.genre == null || options.genre in entry.genres
            val decade = options.decade == null || options.decade == entry.decade
            val time = options.maximumMinutes == null || (millis != null && millis <= options.maximumMinutes * MILLIS_PER_MINUTE)
            val unseen = viewed?.invoke(item) != true
            if (!unseen) hasViewed = true
            if (format && genre && decade && time && unseen) hasUnseen = true
            if (options.unseen && !unseen) return@filter false
            // Count each alternative against the other filters, including the unfiltered choice.
            if (genre && decade && time && formats.size > 1) {
                byFormat.add(null, entry.group)
                byFormat.add(item.kind, entry.group)
            }
            if (format && decade && time) {
                byGenre.add(null, entry.group)
                for (key in entry.genres) byGenre.add(key, entry.group)
            }
            if (format && genre && time) {
                byDecade.add(null, entry.group)
                if (entry.decade != null) byDecade.add(entry.decade, entry.group)
            }
            if (format && genre && decade) {
                byTime.add(null, entry.group)
                if (millis != null) for (minutes in TIME_CHOICES) {
                    if (millis <= minutes * MILLIS_PER_MINUTE) byTime.add(minutes, entry.group)
                }
            }
            format && genre && decade && time
        }
        val ordered = when (options.order) {
            MediaBrowseOrder.Provider -> included
            MediaBrowseOrder.Title -> included.sortedWith(compareBy<MediaBrowseEntry> { it.sortTitle.isBlank() }.thenBy { it.sortTitle })
            MediaBrowseOrder.Recent -> included.sortedWith(compareByDescending<MediaBrowseEntry> { it.releaseDay })
            MediaBrowseOrder.Shortest -> included.sortedBy { duration(it.item) ?: Long.MAX_VALUE }
        }
        val displayed = posters(ordered.map { it.item })
        val letters = if (options.order == MediaBrowseOrder.Title) buildMap {
            var next = 0
            for (entry in ordered) {
                if (displayed.getOrNull(next) !== entry.item) continue
                val letter = entry.sortTitle.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"
                if (letter !in this) put(letter, next)
                next++
            }
        } else emptyMap()
        var previous = 0
        val limits = TIME_CHOICES.filter { minutes ->
            val count = byTime.counts[minutes] ?: 0
            val useful = count > previous && count != byTime.counts[null]
            previous = count
            useful
        }
        return MediaBrowseSelection(
            items = displayed,
            facets = MediaBrowseFacets(
                genres = genres, decades = decades, timeChoices = limits,
                canFilterUnseen = options.unseen || (hasViewed && hasUnseen),
                letterPositions = letters, durationById = if (formats.size == 1) knownDurations else emptyMap(),
                formats = formats, formatCounts = byFormat.counts, genreCounts = byGenre.counts,
                decadeCounts = byDecade.counts, timeCounts = byTime.counts,
                sourceCount = sourceCount, hasDurations = knownDurations.isNotEmpty(),
            ),
            filteredIds = if (options.filterCount > 0 && formats.size == 1) included.mapTo(mutableSetOf()) { it.item.id } else null,
        )
    }
}

// Most entries have no edition group. Allocate sets only for actual duplicate-version menus.
private class FacetCounts<T> {
    val counts = mutableMapOf<T?, Int>()
    private val groups = mutableMapOf<T?, MutableSet<Int>>()

    fun add(key: T?, group: Int?) {
        if (group == null || groups.getOrPut(key) { mutableSetOf() }.add(group)) counts[key] = (counts[key] ?: 0) + 1
    }
}

private class MediaBrowseEntry(
    val item: MediaItem,
    val genres: List<String>,
    val group: Int?,
    titleKey: String?,
) {
    val sortTitle by lazy {
        val title = if (titleKey == null) {
            CatalogSearchQuery.normalize(mediaTitlePresentation(item.name, item.releaseDate).title.replace(LEADING_ARTICLE, ""))
        } else when (titleKey.substringBefore(' ')) {
            "le", "les", "la", "l", "un", "une", "des" -> titleKey.substringAfter(' ')
            else -> titleKey
        }
        if (title.none { it in '0'..'9' }) title else title.replace(DIGITS) { it.value.padStart(12, '0') }
    }
    private val year = catalogReleaseYear(item.releaseDate)?.toIntOrNull()
    val decade = year?.let { it - it % 10 }
    val releaseDay by lazy {
        year?.let {
            val fullDate = item.releaseDate?.let { date -> ISO_DATE.find(date)?.value }
            (fullDate?.let { date -> runCatching { LocalDate.parse(date) }.getOrNull() } ?: LocalDate.of(it, 1, 1)).toEpochDay()
        }
    }
}

private val DIGITS = Regex("\\d+")
private val LEADING_ARTICLE = Regex("^(?:(?:les?|la|une?|des)\\s+|l[’'])", RegexOption.IGNORE_CASE)
private val GENRE_SEPARATOR = Regex("[,;/|]")
private val ISO_DATE = Regex("""^(?:19|20)\d{2}-\d{2}-\d{2}""")
private val TIME_CHOICES = listOf(20, 25, 30, 40, 45, 50, 60, 75, 80, 85, 90, 105, 120, 135, 150)
private const val MILLIS_PER_MINUTE = 60_000L
