package com.popcorn.live.ui.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.geometry.Rect
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalMovieCollection = compositionLocalOf<MovieCollection?> { null }

// An empty item list uses the section's paged reader. Discovery shelves keep their exact order.
internal class MovieCollection(
    val items: List<MediaItem>,
    val onItemSelected: (MediaItem) -> Unit,
    val onFavoriteToggled: (MediaItem) -> Unit,
    val onReturnToRail: () -> Unit,
    val durations: Map<Pair<MediaKind, Int>, Long> = emptyMap(),
    val viewed: Set<Pair<MediaKind, Int>> = emptySet(),
    val favorites: Set<Pair<MediaKind, Int>> = emptySet(),
    val resumes: List<PlaybackProgress> = emptyList(),
    val origin: Rect? = null,
    val reveal: State<Float>? = null,
    val sectionTitle: String? = null,
    val onFilteredItems: (Set<Pair<MediaKind, Int>>?) -> Unit = {},
)

internal const val COLLECTION_COLUMNS = 4
internal const val COLLECTION_ROWS = 3

internal fun collectionTopRow(target: Int, previous: Int, start: Int, end: Int): Int {
    val first = start / COLLECTION_COLUMNS
    val last = ((end - 1) / COLLECTION_COLUMNS - COLLECTION_ROWS + 1).coerceAtLeast(first)
    val selected = target / COLLECTION_COLUMNS
    return previous.coerceIn(selected - COLLECTION_ROWS + 1, selected).coerceIn(first, last)
}

internal val MediaItem.collectionKey get() = kind to id

internal val PlaybackProgress.collectionKey: Pair<MediaKind, Int>?
    get() {
        val id = (parentId ?: itemId).toIntOrNull() ?: return null
        return (if (kind == LibraryItemKind.Series) MediaKind.Series else MediaKind.Movies) to id
    }

internal val CollectionOptionsSaver = listSaver<MediaBrowseOptions, Any>(
    save = { listOf(it.order.name, it.genre.orEmpty(), it.decade ?: 0, it.maximumMinutes ?: 0, it.unseen, it.format?.name.orEmpty()) },
    restore = {
        MediaBrowseOptions(
            order = MediaBrowseOrder.valueOf(it[0] as String),
            genre = (it[1] as String).ifEmpty { null },
            decade = (it[2] as Int).takeUnless { value -> value == 0 },
            maximumMinutes = (it[3] as Int).takeUnless { value -> value == 0 },
            unseen = it[4] as Boolean,
            format = (it[5] as String).takeUnless(String::isEmpty)?.let(MediaKind::valueOf),
        )
    },
)

@Composable
internal fun MovieCollection.rememberSelection(options: MediaBrowseOptions, resume: Boolean, active: Boolean): MediaUiState {
    val publish by rememberUpdatedState(onFilteredItems)
    val visible by rememberUpdatedState(active)
    val progress = remember(resumes) { resumes.mapNotNull { entry -> entry.collectionKey?.let { it to entry } }.toMap() }
    val source = remember(items, progress, resume) {
        if (!resume) items else progress.map { (key, entry) ->
            MediaItem(
                key.second, key.first, entry.episodeResumeLabel()?.series ?: entry.title, "", entry.imageUrl,
                null, null, null, null, entry.containerExtension, 0,
            )
        }
    }
    val index by produceState<MediaBrowseIndex?>(null, source) {
        value = withContext(Dispatchers.Default) { MediaBrowseIndex(source) }
    }
    val selection by produceState<Pair<MediaBrowseOptions, MediaBrowseSelection>?>(null, index, options, durations, viewed, progress) {
        val current = index ?: return@produceState
        val (result, filtered) = withContext(Dispatchers.Default) {
            val runtimes = durations.toMutableMap()
            progress.forEach { (key, entry) -> movieRuntimeMillis(entry, runtimes[key])?.let { runtimes[key] = it } }
            val result = current.selectCollection(options, runtimes, viewed + progress.keys)
            val keys = if (options.filterCount == 0) null else result.items.mapTo(mutableSetOf()) { it.collectionKey }
            result to keys
        }
        value = options to result
        // Search and details can temporarily remove the grid. They must retain the effective scope.
        if (visible) publish(filtered)
    }
    val current = selection
    return remember(current, source, options, progress, resume) {
        val displayed = current?.second?.items ?: source
        MediaUiState(
            visibleItems = displayed,
            browseOptions = current?.first ?: MediaBrowseOptions(),
            browseFacets = current?.second?.facets,
            resumeItems = if (resume) displayed.mapNotNull { progress[it.collectionKey] } else emptyList(),
        )
    }
}
