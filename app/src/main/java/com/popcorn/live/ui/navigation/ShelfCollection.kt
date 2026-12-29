package com.popcorn.live.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.home.HomeCard
import com.popcorn.live.ui.home.HomeShelf
import com.popcorn.live.ui.media.MovieCollection
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.UserLibraryRepository
import kotlinx.coroutines.flow.StateFlow

// A shelf is a snapshot of the titles the visitor was looking at. The full catalog
// uses its existing paged reader. Never materialize it to populate this snapshot.
@Composable
internal fun shelfCollection(
    shelf: HomeShelf?,
    library: UserLibraryRepository,
    completed: () -> StateFlow<Set<String>>,
    select: (MediaItem) -> Unit,
    toggleFavorite: (MediaItem) -> Unit,
    close: () -> Unit,
    filtered: (Set<Pair<MediaKind, Int>>?) -> Unit,
): MovieCollection? {
    if (shelf == null) return null
    val phase = LocalCatalogPage.current.reveal
    val titles = remember(shelf) { shelf.collection.filterIsInstance<HomeCard.Title>() }
    val resumes = remember(shelf) { shelf.collection.filterIsInstance<HomeCard.Resume>().map { it.progress } }
    val favorites = if (titles.isNotEmpty() || resumes.isNotEmpty()) {
        val movies by remember(library) { library.favorites(LibraryItemKind.Movies) }
            .collectAsStateWithLifecycle(emptySet())
        val series by remember(library) { library.favorites(LibraryItemKind.Series) }
            .collectAsStateWithLifecycle(emptySet())
        remember(movies, series) { mediaKeys(movies, series) }
    } else emptySet()
    val viewed = if (titles.isNotEmpty() || resumes.isNotEmpty()) {
        val movies by remember(library) { completed() }.collectAsStateWithLifecycle()
        val series by remember(library) { library.watchedSeriesIds() }.collectAsStateWithLifecycle(null)
        remember(movies, series) { mediaKeys(movies, series.orEmpty()) }
    } else emptySet()
    return remember(shelf, favorites, viewed, phase, select, toggleFavorite, close, filtered) {
        MovieCollection(
            items = titles.map { it.item },
            onItemSelected = select,
            onFavoriteToggled = toggleFavorite,
            onReturnToRail = close,
            durations = titles.mapNotNull { card ->
                card.durationMillis?.let { (card.item.kind to card.item.id) to it }
            }.toMap(),
            onFilteredItems = filtered,
            favorites = favorites,
            viewed = viewed,
            resumes = resumes,
            origin = shelf.origin,
            reveal = phase,
            sectionTitle = if (shelf.discover) "Découverte" else "Cinéma",
        )
    }
}

internal fun mediaKeys(movies: Set<String>, series: Set<String>): Set<Pair<MediaKind, Int>> = buildSet {
    movies.forEach { id -> id.toIntOrNull()?.let { add(MediaKind.Movies to it) } }
    series.forEach { id -> id.toIntOrNull()?.let { add(MediaKind.Series to it) } }
}

internal fun HomeShelf.mediaKeys(): Set<Pair<MediaKind, Int>>? = collection.mapNotNullTo(linkedSetOf()) { card ->
    when (card) {
        is HomeCard.Title -> card.item.kind to card.item.id
        is HomeCard.Resume -> {
            val series = card.progress.kind == LibraryItemKind.Series
            val id = if (series) card.progress.parentId else card.progress.itemId
            id?.toIntOrNull()?.let { (if (series) MediaKind.Series else MediaKind.Movies) to it }
        }
        else -> null
    }
}.takeIf { it.isNotEmpty() }

internal fun Set<Pair<MediaKind, Int>>.predicate(): (MediaItem) -> Boolean =
    { item -> (item.kind to item.id) in this }
