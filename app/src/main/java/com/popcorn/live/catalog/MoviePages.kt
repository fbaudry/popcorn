package com.popcorn.live.catalog

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

internal const val MOVIE_PAGE_SIZE = 40

// These are also the disjoint index prefixes read for the first alphabetical page.
internal val movieArticles = listOf("le ", "les ", "la ", "l ", "un ", "une ", "des ")
private val titleDigits = Regex("""\d+""")

internal fun movieSortKey(normalized: String, ignoreArticle: Boolean = true): String {
    val title = if (ignoreArticle && movieArticles.any { normalized.startsWith(it) }) {
        normalized.substringAfter(' ')
    } else normalized
    if (title.none { it in '0'..'9' }) return title
    return title.replace(titleDigits) { it.value.padStart(12, '0') }
}

internal data class MovieRevision(val number: Long, val ready: Boolean, val hasCache: Boolean)

internal data class MovieScope(
    val revision: Long,
    val category: String? = null,
    val language: String? = null,
    val ids: Set<Int>? = null,
    val query: String = "",
    val groupEditions: Boolean = false,
)

// A compact, revision-checked projection for the sort/filter ribbon, without posters or plots.
internal class MovieBrowseSnapshot(
    val items: List<MediaItem>,
    val versions: Map<Int, List<MediaItem>>,
    val titleKeys: Map<Int, String>,
)

internal interface MoviePages {
    val revisions: Flow<MovieRevision>
    suspend fun prepareMovies()
    suspend fun languages(): List<String>
    suspend fun inLanguage(code: String, ids: List<Int>): Set<Int>
    suspend fun editions(id: Int): List<MediaItem>
    suspend fun browseSnapshot(scope: MovieScope): MovieBrowseSnapshot? = null
    suspend fun initialAlphabeticalPage(revision: Long): MoviePage? = null
    suspend fun open(scope: MovieScope): MovieList
}

// Both catalogues use the same bounded window and restoration cursor.
internal interface SeriesPages {
    suspend fun openSeries(revision: Long, category: String?, favorites: Set<Int>?): MovieList
}

internal interface MovieList {
    val total: Int
    val approximate: Boolean
    suspend fun page(anchor: MovieAnchor?, direction: Int): MoviePage?
}

internal data class MovieAnchor(val id: Int, val index: Int)

internal data class MoviePage(
    val start: Int,
    val items: List<MediaItem>,
    val versions: Map<Int, List<MediaItem>>,
    val previous: Boolean,
    val next: Boolean,
)

data class PageNavigation(
    val start: Int,
    val total: Int,
    val previous: Boolean,
    val next: Boolean,
    val failed: Boolean,
    val select: (index: Int, direction: Int) -> Unit,
)

internal data class MovieWindow(
    val items: List<MediaItem>,
    val versions: Map<Int, List<MediaItem>>,
    val navigation: PageNavigation,
    val approximate: Boolean,
)

// Owned by one profile and rail. Save an identity and a logical rank, never the catalogue.
internal class MovieCursor(initial: MovieAnchor? = null) {
    private data class Selection(val anchor: MovieAnchor?, val direction: Int, val request: Long = 0, val retry: Int = 0)
    private val selection = MutableStateFlow(Selection(initial, 0))

    fun windows(list: MovieList): Flow<MovieWindow> = flow {
        val pages = ArrayDeque<MoviePage>()
        selection.update { Selection(it.anchor, 0, it.request + 1) }
        val requestId = selection.value.request
        val saved = selection.value.anchor
        val initial = list.page(saved, 0) ?: return@flow
        pages.add(initial)
        if (saved != null && initial.items.isNotEmpty()) {
            val group = initial.versions[saved.id]
            val rank = initial.items.indexOfFirst { it.id == saved.id || (group != null && it in group) }
                .takeIf { it >= 0 } ?: (saved.index - initial.start).coerceIn(initial.items.indices)
            val anchor = MovieAnchor(initial.items[rank].id, initial.start + rank)
            selection.update { if (it.request == requestId) it.copy(anchor = anchor) else it }
        }
        var failed = false

        suspend fun publish() {
            val items = pages.flatMap { it.items }
            val start = pages.first().start
            val navigation = PageNavigation(
                start, list.total, pages.first().previous, pages.last().next, failed,
            ) { index, direction ->
                items.getOrNull(index)?.let { movie ->
                    val anchor = MovieAnchor(movie.id, start + index)
                    selection.update {
                        if (it.request != requestId) it
                        else Selection(anchor, direction, requestId, if (direction == 0) 0 else it.retry + 1)
                    }
                }
            }
            val versions = buildMap { for (page in pages) putAll(page.versions) }
            emit(MovieWindow(items, versions, navigation, list.approximate))
        }
        publish()
        selection.collect { request ->
            if (request.request != requestId) return@collect
            val anchor = request.anchor ?: return@collect
            val first = pages.first()
            val last = pages.last()
            val end = last.start + last.items.size
            val move = when {
                last.next && anchor.index >= end - 8 && request.direction >= 0 -> 1
                first.previous && anchor.index < first.start + 8 && request.direction <= 0 -> -1
                else -> return@collect
            }
            val edge = if (move > 0) MovieAnchor(last.items.last().id, end - 1)
                else MovieAnchor(first.items.first().id, first.start)
            try {
                val page = list.page(edge, move) ?: return@collect
                val current = selection.value.anchor ?: return@collect
                // A quick reversal while loading must not evict the newly focused page.
                if (pages.size == 3) {
                    val evicted = if (move > 0) first else last
                    if (current.index in evicted.start until evicted.start + evicted.items.size) return@collect
                    if (move > 0) pages.removeFirst() else pages.removeLast()
                }
                if (move > 0) pages.addLast(page) else pages.addFirst(page)
                failed = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
            publish()
        }
    }
}
