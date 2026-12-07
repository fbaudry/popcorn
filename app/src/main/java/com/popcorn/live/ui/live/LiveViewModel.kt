package com.popcorn.live.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.LiveCatalogRepository
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveChannelOrganization
import com.popcorn.live.catalog.LiveChannelOrganization.Section
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.LiveProgrammeRepository
import com.popcorn.live.catalog.SearchCatalogResult
import com.popcorn.live.catalog.SearchableCatalog
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import com.popcorn.live.sports.SportsEvent
import com.popcorn.live.sports.SportsPhase
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.sports.SportsRepository
import com.popcorn.live.sports.networkKey
import com.popcorn.live.sports.sportsBroadcastChannels
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.UserLibraryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withContext

class LiveViewModel(
    private val repository: LiveCatalogRepository,
    private val userLibraryRepository: UserLibraryRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val programmeRepository: LiveProgrammeRepository? = null,
    private val sportsRepository: SportsRepository? = null,
    private val sportsClock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    val programmeGuides: StateFlow<Map<Int, LiveProgrammeGuide>> =
        programmeRepository?.guides ?: MutableStateFlow<Map<Int, LiveProgrammeGuide>>(emptyMap()).asStateFlow()
    private var programmeDebounce: Job? = null
    private var programmeWindow: Job? = null
    private val programmeLoads = mutableMapOf<Int, Job>()

    fun loadProgrammes(streamId: Int) {
        if (programmeRepository == null) return
        programmeDebounce?.cancel()
        programmeDebounce = viewModelScope.launch {
            delay(180)
            startProgrammeLoad(streamId)
        }
    }

    fun loadProgrammeWindow(streamIds: List<Int>) {
        if (programmeRepository == null) return
        val channels = streamIds.asSequence().filter { it > 0 }.distinct().take(12).toList()
        programmeWindow?.cancel()
        programmeWindow = viewModelScope.launch {
            // Cancel queued windows, not a coalesced request the player may be waiting for.
            delay(180)
            programmeLoads.values.toList().joinAll()
            channels.chunked(3).forEach { batch ->
                batch.mapNotNull(::startProgrammeLoad).joinAll()
            }
        }
    }

    private fun startProgrammeLoad(streamId: Int): Job? {
        val programmes = programmeRepository ?: return null
        programmeLoads[streamId]?.takeIf(Job::isActive)?.let { return it }
        // A repeated player refresh keeps the request already in flight.
        val load = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                withContext(dispatcher) { programmes.load(streamId) }
            } finally {
                programmeLoads.remove(streamId)
            }
        }
        programmeLoads[streamId] = load
        load.start()
        return load
    }
    private val selectedMenuItemId = MutableStateFlow<String?>(null)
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

    private val catalog = combine(
        repository.categories.distinctUntilChanged(),
        repository.channels.distinctUntilChanged(),
    ) { categories, channels ->
        LiveCatalogIndex(categories, channels)
    }.flowOn(dispatcher).shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    val uiState = combine(
        catalog,
        repository.metadata,
        userLibraryRepository.favorites(LibraryItemKind.Live),
        userLibraryRepository.lastPlayback(LibraryItemKind.Live),
        controls,
        ::buildUiState,
    ).flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, LiveUiState())

    private val sportsEvents = MutableStateFlow<Pair<Long, List<SportsEvent>>>(0L to emptyList())
    internal val sportsPosters = combine(catalog, sportsEvents) { index, (now, events) ->
        if (events.isEmpty()) return@combine emptyList()
        val channels = sportsBroadcastChannels(index.organization)
        events.mapNotNull { event ->
            val phase = event.phaseAt(now) ?: return@mapNotNull null
            SportsPoster(event, phase, event.network?.let { channels[networkKey(it)] })
        }.sortedWith(compareBy({ it.phase == SportsPhase.Upcoming }, { it.event.startsAt }))
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refresh(silent = true)
    }

    internal suspend fun refreshSportsWhileVisible() {
        val sports = sportsRepository ?: return
        while (true) {
            val now = sportsClock()
            val events = sports.load(now)
            sportsEvents.value = sportsClock() to events
            delay(15_000)
        }
    }

    fun onMenuItemSelected(menuItemId: String) {
        selectedMenuItemId.value = menuItemId
    }

    fun selectFavorites() {
        selectedMenuItemId.value = CatalogMenuIds.FAVORITES
    }

    fun onSearchChanged(query: String) {
        if (query.isNotBlank() && selectedMenuItemId.value == null) {
            selectedMenuItemId.value = uiState.value.selectedMenuItemId
        }
        searchQuery.value = query
    }

    fun searchEverywhere() {
        onMenuItemSelected(CatalogMenuIds.ALL)
    }

    internal fun searchResults(query: String, menuId: String): Flow<SearchCatalogResult<LiveChannel>> {
        val search = CatalogSearchQuery(query)
        if (search.isBlank) return flowOf(SearchCatalogResult(emptyList()))
        return combine(catalog, userLibraryRepository.favorites(LibraryItemKind.Live)) { index, favorites ->
            val selection = index.selectChannels(search, menuId, favorites.mapNotNull(String::toIntOrNull).toSet())
            SearchCatalogResult(selection.channels, selection.isApproximate)
        }.flowOn(dispatcher)
    }

    fun refresh(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                isRefreshing.value = true
            }

            try {
                withContext(dispatcher) {
                    repository.refresh(force = !silent)
                }
            } finally {
                if (!silent) {
                    isRefreshing.value = false
                }
            }
        }
    }

    fun toggleFavorite(channel: LiveChannel) {
        if (selectedMenuItemId.value == null) {
            selectedMenuItemId.value = uiState.value.selectedMenuItemId
        }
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
        catalog: LiveCatalogIndex,
        metadata: CatalogMetadata,
        favoriteIds: Set<String>,
        lastPlaybackId: String?,
        controls: LiveControls,
    ): LiveUiState {
        val menuItems = catalog.menuItems
        val favoriteChannelIds = favoriteIds.mapNotNull(String::toIntOrNull).toSet()
        val selectedMenuId = controls.selectedMenuItemId
            ?.takeIf { id -> menuItems.any { item -> item.id == id } }
            ?: when {
                favoriteChannelIds.isNotEmpty() && catalog.search.items.any { it.streamId in favoriteChannelIds } ->
                    CatalogMenuIds.FAVORITES
                catalog.organization.groups(Section.France).isNotEmpty() -> FRANCE_MENU
                else -> CatalogMenuIds.ALL
            }
        val selectedCategoryId = CatalogMenuIds.categoryId(selectedMenuId)
        val lastLiveChannelId = lastPlaybackId?.toIntOrNull()
        val query = CatalogSearchQuery(controls.searchQuery)
        val selection = catalog.selectChannels(query, selectedMenuId, favoriteChannelIds)
        val visibleChannels = if (selectedMenuId == CatalogMenuIds.FAVORITES) {
            selection.channels.sortedByDescending { it.streamId == lastLiveChannelId }
        } else selection.channels

        return LiveUiState(
            categories = catalog.categories,
            menuItems = menuItems,
            visibleChannels = visibleChannels,
            variantsByChannelId = selection.variants,
            favoriteChannelIds = favoriteChannelIds,
            lastLiveChannelId = lastLiveChannelId,
            lastLiveChannel = lastLiveChannelId?.let { id -> catalog.search.items.firstOrNull { it.streamId == id } },
            selectedMenuItemId = selectedMenuId,
            selectedCategoryId = selectedCategoryId,
            searchQuery = controls.searchQuery,
            isApproximateSearch = selection.isApproximate,
            searchSuggestions = searchSuggestions(
                query = query,
                names = visibleChannels.map { channel -> channel.name },
            ),
            metadata = metadata,
            isRefreshing = controls.isRefreshing,
            blockingError = metadata.lastRefreshError.takeIf {
                catalog.categories.isEmpty() && catalog.search.items.isEmpty()
            },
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
    val selectedMenuItemId: String?,
    val searchQuery: String,
    val isRefreshing: Boolean,
)

private const val FRANCE_MENU = "organized:france"
private val ORGANIZED_SECTIONS = linkedMapOf(
    FRANCE_MENU to Section.France,
    "organized:sport" to Section.Sport,
    "organized:events" to Section.Events,
    "organized:cinema" to Section.Cinema,
)

private class LiveCatalogIndex(val categories: List<LiveCategory>, channels: List<LiveChannel>) {
    val search = SearchableCatalog(channels, LiveChannel::name)
    val organization = LiveChannelOrganization(categories, channels)
    val menuItems = buildList {
        add(CatalogMenuItem(CatalogMenuIds.FAVORITES, "Favoris", CatalogMenuItemType.Favorites))
        ORGANIZED_SECTIONS.forEach { (id, section) ->
            if (organization.groups(section).isNotEmpty()) {
                add(CatalogMenuItem(id, section.title, CatalogMenuItemType.Category))
            }
        }
        (organization.providerCategories + organization.platformCategories).forEach { category ->
            add(CatalogMenuItem(
                id = CatalogMenuIds.category(category.id),
                title = category.name,
                type = CatalogMenuItemType.Category,
                categoryId = category.id,
            ))
        }
        add(CatalogMenuItem(CatalogMenuIds.ALL, "Toutes les chaînes", CatalogMenuItemType.All))
    }

    fun selectChannels(query: CatalogSearchQuery, menuId: String, favoriteIds: Set<Int>): LiveChannelSelection {
        val groups = ORGANIZED_SECTIONS[menuId]?.let(organization::groups)
        val categoryId = CatalogMenuIds.categoryId(menuId)
        val matches = when {
            groups != null && query.isBlank -> SearchCatalogResult(emptyList())
            groups != null -> {
                val streamIds = groups.asSequence().flatMap { it.variants.asSequence() }
                    .mapTo(mutableSetOf()) { it.channel.streamId }
                search.search(query) { it.streamId in streamIds }
            }
            menuId == CatalogMenuIds.FAVORITES -> search.search(query) { it.streamId in favoriteIds }
            categoryId != null -> search.search(query) { it.categoryId == categoryId }
            else -> search.search(query)
        }
        val visibleGroups = if (groups != null && !query.isBlank) {
            val ids = matches.items.mapTo(mutableSetOf()) { it.streamId }
            groups.filter { group -> group.variants.any { it.channel.streamId in ids } }
        } else groups
        val visible = visibleGroups?.map { it.channel } ?: matches.items
        return LiveChannelSelection(
            channels = visible,
            variants = visibleGroups.orEmpty().filter { it.variants.size > 1 }
                .associate { it.channel.streamId to it.variants },
            isApproximate = matches.isApproximate && visible.isNotEmpty(),
        )
    }
}

private data class LiveChannelSelection(
    val channels: List<LiveChannel>,
    val variants: Map<Int, List<LiveChannelVariant>>,
    val isApproximate: Boolean,
)
