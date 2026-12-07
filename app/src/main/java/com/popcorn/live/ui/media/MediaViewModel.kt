package com.popcorn.live.ui.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SearchCatalogResult
import com.popcorn.live.catalog.SeriesDetails
import com.popcorn.live.catalog.SearchableCatalog
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.catalogLanguageLabels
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.shareIn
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
    private val selectedLanguage = MutableStateFlow<String?>(null)
    private val isRefreshing = MutableStateFlow(false)
    private val selectedSeries = MutableStateFlow<MediaItem?>(null)
    private val seriesDetails = MutableStateFlow<SeriesDetails?>(null)
    private val isLoadingDetails = MutableStateFlow(false)
    private val detailsError = MutableStateFlow<String?>(null)
    private val selectedSeason = MutableStateFlow<Int?>(null)
    private var detailsJob: Job? = null
    private var refreshJob: Job? = null
    private var detailsRequestId = 0L
    private val focusDetails = LinkedHashMap<Int, MediaFocusDetails>()

    private val controls = combine(
        selectedMenuItemId,
        searchQuery,
        isRefreshing,
        selectedSeries,
        seriesDetails,
        isLoadingDetails,
        detailsError,
        selectedSeason,
        selectedLanguage,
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
            selectedLanguage = values[8] as String?,
        )
    }

    private val catalogItems = flow {
        var preview = if (kind == MediaKind.Movies) repository.cachedMoviePreview(INITIAL_MOVIE_COUNT) else emptyList()
        if (preview.isNotEmpty()) emit(MediaCatalogItems(preview, isMoviePreview = true))
        repository.observeItems(kind).collect { read ->
            if (!read.failed) preview = emptyList()
            val usePreview = read.failed && read.items.isEmpty() && preview.isNotEmpty()
            emit(MediaCatalogItems(if (usePreview) preview else read.items, isMoviePreview = usePreview, readFailed = read.failed))
        }
    }.distinctUntilChanged()

    private val catalog = combine(
        repository.categories(kind).distinctUntilChanged(),
        catalogItems,
        ::MediaCatalogIndex,
    ).flowOn(dispatcher).shareIn(viewModelScope, SharingStarted.Lazily, replay = 1)

    val uiState = combine(
        catalog,
        repository.metadata(kind),
        userLibraryRepository.favorites(kind.toLibraryItemKind()),
        userLibraryRepository.progress(kind.toLibraryItemKind()),
        userLibraryRepository.watchedEpisodeIds(),
        controls,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        buildUiState(
            catalog = values[0] as MediaCatalogIndex,
            metadata = values[1] as CatalogMetadata,
            favoriteIds = values[2] as Set<String>,
            progress = values[3] as List<PlaybackProgress>,
            watchedEpisodeIds = values[4] as Set<String>,
            controls = values[5] as MediaControls,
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
        searchQuery.value = query
        clearSeriesSelection()
    }

    internal fun searchResults(
        text: String,
        menuId: String,
        language: String?,
    ): Flow<SearchCatalogResult<MediaItem>> = combine(
        catalog,
        userLibraryRepository.favorites(kind.toLibraryItemKind()),
        userLibraryRepository.progress(kind.toLibraryItemKind()),
    ) { index, favorites, progress ->
        val query = CatalogSearchQuery(text)
        if (query.isBlank || index.isMoviePreview) {
            SearchCatalogResult(emptyList())
        } else if (menuId == CatalogMenuIds.RESUME) {
            val ids = progress.mapNotNull { item ->
                (if (kind == MediaKind.Series) item.parentId else item.itemId)?.toIntOrNull()
            }.toSet()
            index.search.search(query) { it.id in ids && index.matchesLanguage(it.id, language) }
        } else {
            searchCatalog(index, query, menuId, language, favorites.mapNotNull(String::toIntOrNull).toSet())
        }
    }.flowOn(dispatcher)

    fun selectLanguage(language: String?) {
        selectedLanguage.value = language
        clearSeriesSelection()
    }

    fun searchEverywhere() {
        selectedLanguage.value = null
        onMenuItemSelected(CatalogMenuIds.ALL)
    }

    fun refresh(silent: Boolean = false) {
        if (silent && refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            if (!silent) {
                isRefreshing.value = true
            }

            try {
                withContext(dispatcher) {
                    repository.refresh(kind, force = !silent)
                }
            } finally {
                if (!silent) {
                    isRefreshing.value = false
                }
            }
        }
    }

    internal suspend fun loadFocusDetails(item: MediaItem): MediaFocusDetails? {
        focusDetails[item.id]?.let { return it }
        val details = try {
            withContext(dispatcher) {
                when (item.kind) {
                    MediaKind.Movies -> repository.movieDetails(item).movie.let {
                        MediaFocusDetails(it.plot, it.releaseDate)
                    }
                    MediaKind.Series -> repository.seriesDetails(item).let {
                        MediaFocusDetails(it.plot, it.releaseDate)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        if (focusDetails.size >= 48) focusDetails.remove(focusDetails.keys.first())
        focusDetails[item.id] = details
        return details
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
                val cached = withContext(dispatcher) { repository.itemIfReadable(MediaKind.Series, series.id) } ?: series
                if (detailsRequestId == requestId) selectedSeries.value = cached
                val (details, initialSeason) = withContext(dispatcher) {
                    val details = repository.seriesDetails(cached)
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
                progress.parentId?.toIntOrNull()?.let { repository.itemIfReadable(kind, it) }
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
        catalog: MediaCatalogIndex,
        metadata: CatalogMetadata,
        favoriteIds: Set<String>,
        progress: List<PlaybackProgress>,
        watchedEpisodeIds: Set<String>,
        controls: MediaControls,
    ): MediaUiState {
        val categories = catalog.categories
        val items = catalog.search.items
        val menuItems = mediaMenuItems(categories)
        val selectedMenuId = controls.selectedMenuItemId
            .takeIf { id -> menuItems.any { item -> item.id == id } }
            ?: CatalogMenuIds.ALL
        val selectedCategoryId = CatalogMenuIds.categoryId(selectedMenuId)
        val language = controls.selectedLanguage?.takeIf { it in catalog.languageChoices }
        val favoriteItemIds = favoriteIds.mapNotNull(String::toIntOrNull).toSet()
        val query = CatalogSearchQuery(controls.searchQuery)
        val searchResult = when {
            selectedMenuId == CatalogMenuIds.RESUME -> SearchCatalogResult<MediaItem>(emptyList())
            catalog.isMoviePreview && (selectedMenuId != CatalogMenuIds.ALL || !query.isBlank || language != null) ->
                SearchCatalogResult(emptyList())
            else -> searchCatalog(catalog, query, selectedMenuId, language, favoriteItemIds)
        }
        val visibleItems = searchResult.items
        val resumeItems = progress.sortedByDescending { it.updatedAtMillis }
            .distinctBy { if (kind == MediaKind.Series) it.parentId ?: it.itemId else it.itemId }
            .filter { item ->
                val catalogId = if (kind == MediaKind.Series) item.parentId else item.itemId
                query.matches(item.title) && catalog.matchesLanguage(catalogId?.toIntOrNull(), language)
            }

        return MediaUiState(
            categories = categories,
            menuItems = menuItems,
            visibleItems = visibleItems,
            isMoviePreview = catalog.isMoviePreview,
            favoriteItemIds = favoriteItemIds,
            progressByItemId = progress.associateBy { item -> item.itemId },
            resumeItems = resumeItems,
            selectedMenuItemId = selectedMenuId,
            selectedCategoryId = selectedCategoryId,
            languageChoices = catalog.languageChoices,
            selectedLanguage = language,
            searchQuery = controls.searchQuery,
            isApproximateSearch = searchResult.isApproximate && visibleItems.isNotEmpty(),
            searchSuggestions = searchSuggestions(
                query = query,
                names = if (selectedMenuId == CatalogMenuIds.RESUME) {
                    resumeItems.asSequence().map { item -> item.title }
                } else {
                    visibleItems.asSequence().map { item -> catalogDisplayTitle(item.name) }
                },
            ),
            metadata = metadata,
            isRefreshing = controls.isRefreshing,
            catalogReadFailed = catalog.readFailed,
            blockingError = when {
                catalog.readFailed && (items.isEmpty() || (catalog.isMoviePreview && visibleItems.isEmpty())) ->
                    "Le catalogue enregistré n’a pas pu être lu."
                categories.isEmpty() && items.isEmpty() -> metadata.lastRefreshError
                else -> null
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

    private fun searchCatalog(
        catalog: MediaCatalogIndex,
        query: CatalogSearchQuery,
        menuId: String,
        language: String?,
        favorites: Set<Int>,
    ): SearchCatalogResult<MediaItem> {
        if (menuId == CatalogMenuIds.ALL && language == null) return catalog.search.search(query)
        val categoryId = CatalogMenuIds.categoryId(menuId)
        return catalog.search.search(query) { item ->
            val inMenu = when {
                menuId == CatalogMenuIds.FAVORITES -> item.id in favorites
                categoryId != null -> item.categoryId == categoryId
                else -> true
            }
            inMenu && catalog.matchesLanguage(item.id, language)
        }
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
        names: Sequence<String>,
    ): List<String> {
        if (query.isBlank) {
            return emptyList()
        }

        return names
            .distinctBy { name -> name.lowercase() }
            .take(MAX_SEARCH_SUGGESTIONS)
            .toList()
    }

    private companion object {
        const val INITIAL_MOVIE_COUNT = 40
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
    val selectedLanguage: String?,
)

private data class MediaCatalogItems(
    val items: List<MediaItem>,
    val isMoviePreview: Boolean,
    val readFailed: Boolean = false,
)

private class MediaCatalogIndex(val categories: List<MediaCategory>, catalog: MediaCatalogItems) {
    val isMoviePreview = catalog.isMoviePreview
    val readFailed = catalog.readFailed
    val search = SearchableCatalog(catalog.items, MediaItem::name)
    private val categoryLanguages = categories.associate { category ->
        category.id to catalogLanguageLabels(category.name).mapNotNull(::mediaLanguageCode)
    }
    private val languagesByItemId = buildMap {
        for (item in catalog.items) {
            val explicit = mediaTitlePresentation(item.name, item.releaseDate).versionLabels.mapNotNull(::mediaLanguageCode)
            val languages = explicit.ifEmpty { categoryLanguages[item.categoryId].orEmpty() }
            if (languages.isNotEmpty()) put(item.id, languages)
        }
    }
    val languageChoices = languagesByItemId.values.asSequence()
        .flatten().distinct().sortedBy(::mediaLanguageLabel).toList()

    fun matchesLanguage(itemId: Int?, language: String?): Boolean =
        language == null || (itemId != null && language in languagesByItemId[itemId].orEmpty())
}
