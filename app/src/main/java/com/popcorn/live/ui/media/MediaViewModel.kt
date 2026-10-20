package com.popcorn.live.ui.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SeriesDetails
import com.popcorn.live.catalog.SearchableCatalog
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.user.toLibraryItemKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class MediaViewModel(
    private val kind: MediaKind,
    private val repository: MediaCatalogRepository,
    private val userLibraryRepository: UserLibraryRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val selectedMenuItemId = MutableStateFlow(CatalogMenuIds.ALL)
    private val searchQuery = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(false)
    private val selectedSeries = MutableStateFlow<MediaItem?>(null)
    private val seriesDetails = MutableStateFlow<SeriesDetails?>(null)
    private val isLoadingDetails = MutableStateFlow(false)
    private val detailsError = MutableStateFlow<String?>(null)
    private val selectedSeason = MutableStateFlow<Int?>(null)
    private var detailsJob: Job? = null
    private var detailsRequestId = 0L

    private val controls = combine(
        selectedMenuItemId,
        searchQuery,
        isRefreshing,
        selectedSeries,
        seriesDetails,
        isLoadingDetails,
        detailsError,
        selectedSeason,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        MediaControls(
            selectedMenuItemId = values[0] as String,
            searchQuery = values[1] as String,
            isRefreshing = values[2] as Boolean,
            selectedSeries = values[3] as MediaItem?,
            seriesDetails = values[4] as SeriesDetails?,
            isLoadingDetails = values[5] as Boolean,
            detailsError = values[6] as String?,
            selectedSeason = values[7] as Int?,
        )
    }

    val uiState = combine(
        repository.categories(kind),
        repository.items(kind).distinctUntilChanged().map { items -> SearchableCatalog(items, MediaItem::name) },
        repository.metadata(kind),
        userLibraryRepository.favorites(kind.toLibraryItemKind()),
        userLibraryRepository.progress(kind.toLibraryItemKind()),
        userLibraryRepository.watchedEpisodeIds(),
        controls,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        buildUiState(
            categories = values[0] as List<MediaCategory>,
            catalog = values[1] as SearchableCatalog<MediaItem>,
            metadata = values[2] as CatalogMetadata,
            favoriteIds = values[3] as Set<String>,
            progress = values[4] as List<PlaybackProgress>,
            watchedEpisodeIds = values[5] as Set<String>,
            controls = values[6] as MediaControls,
        )
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, MediaUiState())

    init {
        refresh(silent = true)
    }

    fun onMenuItemSelected(menuItemId: String) {
        selectedMenuItemId.value = menuItemId
        clearSeriesSelection()
    }

    fun selectFavorites() {
        selectedMenuItemId.value = CatalogMenuIds.FAVORITES
        clearSeriesSelection()
    }

    fun onSearchChanged(query: String) {
        if (query.isNotBlank()) {
            selectedMenuItemId.value = CatalogMenuIds.ALL
        }
        searchQuery.value = query
        clearSeriesSelection()
    }

    fun refresh(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                isRefreshing.value = true
            }

            try {
                withContext(dispatcher) {
                    repository.refresh(kind)
                }
            } finally {
                if (!silent) {
                    isRefreshing.value = false
                }
            }
        }
    }

    fun toggleFavorite(item: MediaItem) {
        viewModelScope.launch {
            withContext(dispatcher) {
                userLibraryRepository.toggleFavorite(
                    kind = item.kind.toLibraryItemKind(),
                    itemId = item.id.toString(),
                )
            }
        }
    }

    fun onSeriesSelected(series: MediaItem) {
        if (kind != MediaKind.Series) {
            return
        }

        val requestId = ++detailsRequestId
        detailsJob?.cancel()
        selectedSeries.value = series
        selectedSeason.value = null
        seriesDetails.value = null
        detailsError.value = null
        isLoadingDetails.value = true

        detailsJob = viewModelScope.launch {
            try {
                val (details, initialSeason) = withContext(dispatcher) {
                    val details = repository.seriesDetails(series)
                    val viewing = seriesViewingState(
                        seriesId = series.id, episodes = details.episodes,
                        progress = userLibraryRepository.progress(kind.toLibraryItemKind()).first(),
                        watchedEpisodeIds = userLibraryRepository.watchedEpisodeIds().first(), selectedSeason = null,
                    )
                    details to viewing.selectedSeason
                }
                if (detailsRequestId == requestId) {
                    selectedSeason.value = initialSeason
                    seriesDetails.value = details
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (detailsRequestId == requestId) {
                    detailsError.value = "Impossible de charger les épisodes. Réessaie dans un instant."
                }
            } finally {
                if (detailsRequestId == requestId) isLoadingDetails.value = false
            }
        }
    }

    fun onSeasonSelected(season: Int) {
        selectedSeason.value = season
    }

    fun retrySeriesDetails() {
        selectedSeries.value?.let(::onSeriesSelected)
    }

    fun setEpisodeWatched(episodeId: String, watched: Boolean) {
        val seriesId = selectedSeries.value?.id?.toString() ?: return
        viewModelScope.launch {
            withContext(dispatcher) { userLibraryRepository.setEpisodeWatched(seriesId, episodeId, watched) }
        }
    }

    fun onSeriesResumeSelected(progress: PlaybackProgress, onMissingSeries: () -> Unit = {}) {
        viewModelScope.launch {
            val series = withContext(dispatcher) {
                repository.items(kind).first().firstOrNull { it.id.toString() == progress.parentId }
            }
            if (series != null) onSeriesSelected(series) else onMissingSeries()
        }
    }

    fun clearSeriesSelection() {
        detailsRequestId++
        detailsJob?.cancel()
        detailsJob = null
        selectedSeries.value = null
        selectedSeason.value = null
        seriesDetails.value = null
        detailsError.value = null
        isLoadingDetails.value = false
    }

    private fun buildUiState(
        categories: List<MediaCategory>,
        catalog: SearchableCatalog<MediaItem>,
        metadata: CatalogMetadata,
        favoriteIds: Set<String>,
        progress: List<PlaybackProgress>,
        watchedEpisodeIds: Set<String>,
        controls: MediaControls,
    ): MediaUiState {
        val items = catalog.items
        val menuItems = mediaMenuItems(categories)
        val selectedMenuId = controls.selectedMenuItemId
            .takeIf { id -> menuItems.any { item -> item.id == id } }
            ?: CatalogMenuIds.ALL
        val selectedCategoryId = CatalogMenuIds.categoryId(selectedMenuId)
        val favoriteItemIds = favoriteIds.mapNotNull(String::toIntOrNull).toSet()
        val query = CatalogSearchQuery(controls.searchQuery)
        val searchResult = catalog.search(query)
        val visibleItems = searchResult.items
            .filter { item ->
                when {
                    selectedMenuId == CatalogMenuIds.FAVORITES -> item.id in favoriteItemIds
                    selectedMenuId == CatalogMenuIds.RESUME -> false
                    selectedCategoryId != null -> item.categoryId == selectedCategoryId
                    else -> true
                }
            }
        val resumeItems = progress.sortedByDescending { it.updatedAtMillis }
            .distinctBy { if (kind == MediaKind.Series) it.parentId ?: it.itemId else it.itemId }
            .filter { item ->
                query.matches(item.title)
            }

        return MediaUiState(
            categories = categories,
            menuItems = menuItems,
            visibleItems = visibleItems,
            favoriteItemIds = favoriteItemIds,
            progressByItemId = progress.associateBy { item -> item.itemId },
            resumeItems = resumeItems,
            selectedMenuItemId = selectedMenuId,
            selectedCategoryId = selectedCategoryId,
            searchQuery = controls.searchQuery,
            isApproximateSearch = searchResult.isApproximate && visibleItems.isNotEmpty(),
            searchSuggestions = searchSuggestions(
                query = query,
                names = if (selectedMenuId == CatalogMenuIds.RESUME) {
                    resumeItems.map { item -> item.title }
                } else {
                    visibleItems.map { item -> item.name }
                },
            ),
            metadata = metadata,
            isRefreshing = controls.isRefreshing,
            blockingError = metadata.lastRefreshError.takeIf {
                categories.isEmpty() && items.isEmpty()
            },
            selectedSeries = controls.selectedSeries,
            seriesDetails = controls.seriesDetails,
            isLoadingDetails = controls.isLoadingDetails,
            detailsError = controls.detailsError,
            seriesViewing = controls.selectedSeries?.let { series ->
                seriesViewingState(
                    seriesId = series.id,
                    episodes = controls.seriesDetails?.episodes.orEmpty(),
                    progress = progress,
                    watchedEpisodeIds = watchedEpisodeIds,
                    selectedSeason = controls.selectedSeason,
                )
            } ?: SeriesViewingState(),
        )
    }

    private fun mediaMenuItems(categories: List<MediaCategory>): List<CatalogMenuItem> =
        listOf(
            CatalogMenuItem(
                id = CatalogMenuIds.ALL,
                title = if (kind == MediaKind.Movies) "Tous les films" else "Toutes les séries",
                type = CatalogMenuItemType.All,
            ),
            CatalogMenuItem(
                id = CatalogMenuIds.FAVORITES,
                title = "Favoris",
                type = CatalogMenuItemType.Favorites,
            ),
            CatalogMenuItem(
                id = CatalogMenuIds.RESUME,
                title = "Reprendre",
                type = CatalogMenuItemType.Resume,
            ),
        ) + categories.map { category ->
            CatalogMenuItem(
                id = CatalogMenuIds.category(category.id),
                title = category.name,
                type = CatalogMenuItemType.Category,
                categoryId = category.id,
            )
        }

    private fun searchSuggestions(
        query: CatalogSearchQuery,
        names: List<String>,
    ): List<String> {
        if (query.isBlank) {
            return emptyList()
        }

        return names
            .asSequence()
            .distinctBy { name -> name.lowercase() }
            .take(MAX_SEARCH_SUGGESTIONS)
            .toList()
    }

    private companion object {
        const val MAX_SEARCH_SUGGESTIONS = 6
    }
}

class MoviesViewModel(
    repository: MediaCatalogRepository,
    userLibraryRepository: UserLibraryRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MediaViewModel(MediaKind.Movies, repository, userLibraryRepository, dispatcher)

class SeriesViewModel(
    repository: MediaCatalogRepository,
    userLibraryRepository: UserLibraryRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MediaViewModel(MediaKind.Series, repository, userLibraryRepository, dispatcher)

private data class MediaControls(
    val selectedMenuItemId: String,
    val searchQuery: String,
    val isRefreshing: Boolean,
    val selectedSeries: MediaItem?,
    val seriesDetails: SeriesDetails?,
    val isLoadingDetails: Boolean,
    val detailsError: String?,
    val selectedSeason: Int?,
)
