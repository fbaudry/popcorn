package com.popcorn.live.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.LiveCatalogRepository
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.LiveProgrammeRepository
import com.popcorn.live.catalog.SearchableCatalog
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.UserLibraryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LiveViewModel(
    private val repository: LiveCatalogRepository,
    private val userLibraryRepository: UserLibraryRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val programmeRepository: LiveProgrammeRepository? = null,
) : ViewModel() {
    val programmeGuides: StateFlow<Map<Int, LiveProgrammeGuide>> =
        programmeRepository?.guides ?: MutableStateFlow<Map<Int, LiveProgrammeGuide>>(emptyMap()).asStateFlow()
    private var programmeDebounce: Job? = null
    private val programmeLoads = mutableMapOf<Int, Job>()

    fun loadProgrammes(streamId: Int, forceRefresh: Boolean = false) {
        val programmes = programmeRepository ?: return
        programmeDebounce?.cancel()
        programmeDebounce = viewModelScope.launch {
            if (!forceRefresh) delay(180)
            if (programmeLoads[streamId]?.isActive == true) return@launch
            // A started request may serve the player immediately after the guide.
            // Only cancel the focus debounce; let in-flight requests finish into the cache.
            val load = viewModelScope.launch(start = CoroutineStart.LAZY) {
                try {
                    withContext(dispatcher) { programmes.load(streamId, forceRefresh) }
                } finally {
                    programmeLoads.remove(streamId)
                }
            }
            programmeLoads[streamId] = load
            load.start()
        }
    }
    private val selectedMenuItemId = MutableStateFlow(CatalogMenuIds.ALL)
    private val searchQuery = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(false)
    private val controls = combine(
        selectedMenuItemId,
        searchQuery,
        isRefreshing,
    ) { selectedMenuItemId, searchQuery, isRefreshing ->
        LiveControls(
            selectedMenuItemId = selectedMenuItemId,
            searchQuery = searchQuery,
            isRefreshing = isRefreshing,
        )
    }

    val uiState = combine(
        repository.categories,
        repository.channels.distinctUntilChanged().map { channels -> SearchableCatalog(channels, LiveChannel::name) },
        repository.metadata,
        userLibraryRepository.favorites(LibraryItemKind.Live),
        userLibraryRepository.lastPlayback(LibraryItemKind.Live),
        controls,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        buildUiState(
            categories = values[0] as List<LiveCategory>,
            catalog = values[1] as SearchableCatalog<LiveChannel>,
            metadata = values[2] as CatalogMetadata,
            favoriteIds = values[3] as Set<String>,
            lastPlaybackId = values[4] as String?,
            controls = values[5] as LiveControls,
        )
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, LiveUiState())

    init {
        refresh(silent = true)
    }

    fun onMenuItemSelected(menuItemId: String) {
        selectedMenuItemId.value = menuItemId
    }

    fun selectFavorites() {
        selectedMenuItemId.value = CatalogMenuIds.FAVORITES
    }

    fun onSearchChanged(query: String) {
        if (query.isNotBlank()) {
            selectedMenuItemId.value = CatalogMenuIds.ALL
        }
        searchQuery.value = query
    }

    fun refresh(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                isRefreshing.value = true
            }

            try {
                withContext(dispatcher) {
                    repository.refresh()
                }
            } finally {
                if (!silent) {
                    isRefreshing.value = false
                }
            }
        }
    }

    fun toggleFavorite(channel: LiveChannel) {
        viewModelScope.launch {
            withContext(dispatcher) {
                userLibraryRepository.toggleFavorite(
                    kind = LibraryItemKind.Live,
                    itemId = channel.streamId.toString(),
                )
            }
        }
    }

    fun recordLastLiveChannel(channel: LiveChannel) {
        viewModelScope.launch {
            withContext(dispatcher) {
                userLibraryRepository.recordLastLiveChannel(channel.streamId)
            }
        }
    }

    private fun buildUiState(
        categories: List<LiveCategory>,
        catalog: SearchableCatalog<LiveChannel>,
        metadata: CatalogMetadata,
        favoriteIds: Set<String>,
        lastPlaybackId: String?,
        controls: LiveControls,
    ): LiveUiState {
        val channels = catalog.items
        val menuItems = liveMenuItems(categories)
        val selectedMenuId = controls.selectedMenuItemId
            .takeIf { id -> menuItems.any { item -> item.id == id } }
            ?: CatalogMenuIds.ALL
        val selectedCategoryId = CatalogMenuIds.categoryId(selectedMenuId)
        val favoriteChannelIds = favoriteIds.mapNotNull(String::toIntOrNull).toSet()
        val query = CatalogSearchQuery(controls.searchQuery)
        val searchResult = catalog.search(query)
        val visibleChannels = searchResult.items
            .filter { channel ->
                when {
                    selectedMenuId == CatalogMenuIds.FAVORITES -> channel.streamId in favoriteChannelIds
                    selectedCategoryId != null -> channel.categoryId == selectedCategoryId
                    else -> true
                }
            }
            .let { filteredChannels ->
                val lastLiveChannelId = lastPlaybackId?.toIntOrNull()
                if (selectedMenuId == CatalogMenuIds.FAVORITES && lastLiveChannelId != null) {
                    filteredChannels.sortedByDescending { channel -> channel.streamId == lastLiveChannelId }
                } else {
                    filteredChannels
                }
            }

        return LiveUiState(
            categories = categories,
            menuItems = menuItems,
            visibleChannels = visibleChannels,
            favoriteChannelIds = favoriteChannelIds,
            lastLiveChannelId = lastPlaybackId?.toIntOrNull(),
            selectedMenuItemId = selectedMenuId,
            selectedCategoryId = selectedCategoryId,
            searchQuery = controls.searchQuery,
            isApproximateSearch = searchResult.isApproximate && visibleChannels.isNotEmpty(),
            searchSuggestions = searchSuggestions(
                query = query,
                names = visibleChannels.map { channel -> channel.name },
            ),
            metadata = metadata,
            isRefreshing = controls.isRefreshing,
            blockingError = metadata.lastRefreshError.takeIf {
                categories.isEmpty() && channels.isEmpty()
            },
        )
    }

    private fun liveMenuItems(categories: List<LiveCategory>): List<CatalogMenuItem> =
        listOf(
            CatalogMenuItem(
                id = CatalogMenuIds.ALL,
                title = "Toutes les chaînes",
                type = CatalogMenuItemType.All,
            ),
            CatalogMenuItem(
                id = CatalogMenuIds.FAVORITES,
                title = "Favoris",
                type = CatalogMenuItemType.Favorites,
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

private data class LiveControls(
    val selectedMenuItemId: String,
    val searchQuery: String,
    val isRefreshing: Boolean,
)
