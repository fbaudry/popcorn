package com.popcorn.live.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.LiveCatalogRepository
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelClassifier
import com.popcorn.live.catalog.LiveChannelOrganization
import com.popcorn.live.catalog.LiveCountry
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
    popcornCategories: Flow<Boolean> = flowOf(false),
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

    private val viewerCountry = MutableStateFlow<LiveCountry?>(null)

    internal fun setViewerCountry(country: String?) {
        viewerCountry.value = country?.let(LiveCountry::fromLabel)
    }

    private val guide = combine(catalog, popcornCategories, viewerCountry) { index, useThemes, country ->
        index.guide(useThemes, country)
    }

    val uiState = combine(
        guide,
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
        val station = query.trim()
        return combine(catalog, userLibraryRepository.favorites(LibraryItemKind.Live)) { index, favorites ->
            val selection = index.selectChannels(search, menuId, favorites.mapNotNull(String::toIntOrNull).toSet())
            val (exact, partial) = selection.items.partition { it.name.equals(station, ignoreCase = true) }
            SearchCatalogResult(exact + partial, selection.isApproximate)
        }.flowOn(dispatcher)
    }

    fun refresh(silent: Boolean = false) {
        if (!silent && !isRefreshing.compareAndSet(false, true)) return
        viewModelScope.launch {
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
        val id = uiState.value.favoriteSourceId(channel.streamId) ?: channel.streamId
        viewModelScope.launch {
            withContext(dispatcher) {
                userLibraryRepository.toggleFavorite(
                    kind = LibraryItemKind.Live,
                    itemId = id.toString(),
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
        guide: LiveGuide,
        metadata: CatalogMetadata,
        favoriteIds: Set<String>,
        lastPlaybackId: String?,
        controls: LiveControls,
    ): LiveUiState {
        val (catalog, menuItems, nationalChannels) = guide
        val favoriteChannelIds = favoriteIds.mapNotNull(String::toIntOrNull).toSet()
        val selectedMenuId = when {
            controls.selectedMenuItemId != null ->
                controls.selectedMenuItemId.takeIf { id -> menuItems.any { it.id == id } } ?: CatalogMenuIds.ALL
            favoriteChannelIds.any { it in catalog.channelsById } ->
                CatalogMenuIds.FAVORITES
            else -> CatalogMenuIds.ALL
        }
        val selectedCategoryId = CatalogMenuIds.categoryId(selectedMenuId)
        val lastLiveChannelId = lastPlaybackId?.toIntOrNull()
        val query = CatalogSearchQuery(controls.searchQuery)
        val selection = catalog.selectChannels(query, selectedMenuId, favoriteChannelIds)
        val visibleChannels = if (selectedMenuId == CatalogMenuIds.FAVORITES) {
            selection.items.sortedByDescending { it.streamId == lastLiveChannelId }
        } else selection.items

        return LiveUiState(
            categories = catalog.categories,
            menuItems = menuItems,
            visibleChannels = visibleChannels,
            variantsByChannelId = if (selectedMenuId == CatalogMenuIds.FAVORITES) emptyMap() else catalog.sourcesByStreamId,
            allChannels = catalog.allChannels,
            channelsById = catalog.channelsById,
            countryMenuByCategoryId = catalog.countryMenuByCategoryId,
            nationalChannels = nationalChannels,
            sourcesByStreamId = catalog.sourcesByStreamId,
            favoriteChannelIds = favoriteChannelIds,
            lastLiveChannelId = lastLiveChannelId,
            lastLiveChannel = lastLiveChannelId?.let(catalog.channelsById::get),
            selectedMenuItemId = selectedMenuId,
            selectedCategoryId = selectedCategoryId,
            searchQuery = controls.searchQuery,
            isApproximateSearch = selection.isApproximate,
            searchSuggestions = searchSuggestions(query, visibleChannels),
            metadata = metadata,
            isRefreshing = controls.isRefreshing,
            blockingError = metadata.lastRefreshError.takeIf {
                catalog.categories.isEmpty() && catalog.search.items.isEmpty()
            },
        )
    }

    private fun searchSuggestions(
        query: CatalogSearchQuery,
        channels: List<LiveChannel>,
    ): List<String> {
        if (query.isBlank) {
            return emptyList()
        }

        return channels
            .asSequence()
            .map { it.name }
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

private data class LiveGuide(
    val catalog: LiveCatalogIndex,
    val menuItems: List<CatalogMenuItem>,
    val nationalChannels: List<LiveChannel> = emptyList(),
)

private val LiveCountry.menuId: String get() = "country:$name"

private val countriesByMenuId = LiveCountry.entries.associateBy { it.menuId }

private class LiveCatalogIndex(val categories: List<LiveCategory>, channels: List<LiveChannel>) {
    val search = SearchableCatalog(channels.filterNot { it.isSectionLabel }, LiveChannel::name)
    val channelsById = search.items.associateBy { it.streamId }
    val organization = LiveChannelOrganization(categories, search.items)
    val sourcesByStreamId = organization.groupsByStreamId.mapValues { it.value.variants }
    val allChannels = organization.allChannels

    val countryMenuByCategoryId = buildMap {
        for (category in categories) {
            organization.country(category.id)?.let { put(category.id, it.menuId) }
        }
    }

    private val channelsByCategory = search.items.groupBy { it.categoryId }
        .mapValues { (_, channels) -> stations(channels, LiveChannel::categoryId) }
    private val channelsByTheme = search.items.filter { it.popcornCategory != null }.groupBy { it.popcornCategory }
        .mapValues { (_, channels) -> stations(channels, LiveChannel::popcornCategory) }

    private val themeMenuItems = buildList {
        addAll(livePrimaryFilters)
        for (theme in LiveChannelClassifier.themes) {
            if (theme in channelsByTheme) {
                add(CatalogMenuItem(CatalogMenuIds.theme(theme), theme, CatalogMenuItemType.Category))
            }
        }
    }

    private val menuItems = buildList {
        addAll(livePrimaryFilters)
        val available = categories.filter { it.id.isNotBlank() && it.id in channelsByCategory }
        val counts = available.groupingBy { it.name }.eachCount()
        val numbers = mutableMapOf<String, Int>()
        for (category in available) {
            val label = category.name.ifBlank { "Rubrique" }
            val title = if (counts.getValue(category.name) == 1) label else {
                val n = (numbers[category.name] ?: 0) + 1
                numbers[category.name] = n
                "$label · $n"
            }
            add(CatalogMenuItem(
                id = CatalogMenuIds.category(category.id),
                title = title,
                type = CatalogMenuItemType.Category,
                categoryId = category.id,
            ))
        }
    }

    fun guide(useThemes: Boolean, country: LiveCountry?): LiveGuide {
        val base = if (useThemes) themeMenuItems else menuItems
        if (country == null) return LiveGuide(this, base)
        val stations = organization.channelsByCountry[country] ?: return LiveGuide(this, base)
        // Reuse a single existing bouquet, including its opaque ID. When there are
        // several, keep each one accessible alongside the combined country filter.
        val single = menuItems.singleOrNull { organization.country(it.categoryId) == country }
        val promoted = single ?: CatalogMenuItem(
            country.menuId,
            if (base.any { it.title == country.title }) "${country.title} · Toutes" else country.title,
            CatalogMenuItemType.Category,
        )
        val filters = buildList {
            addAll(livePrimaryFilters)
            add(promoted)
            for (item in base.drop(livePrimaryFilters.size)) if (item.id != promoted.id) add(item)
        }

        val live = stations.asSequence().filter {
            it.streamId > 0 && it.streamType == "live" && it.name.isNotBlank() && it.popcornCategory != "Radios"
        }
        val national = (live.filter { it.popcornCategory == "Généralistes" } + live)
            .distinctBy { it.streamId }.take(4).toList()
        return LiveGuide(this, filters, national)
    }

    fun selectChannels(query: CatalogSearchQuery, menuId: String, favoriteIds: Set<Int>): SearchCatalogResult<LiveChannel> {
        if (menuId == CatalogMenuIds.FAVORITES) return search.search(query) { it.streamId in favoriteIds }
        val country = countriesByMenuId[menuId]
        if (country != null) {
            if (query.isBlank) return SearchCatalogResult(organization.channelsByCountry[country].orEmpty())
            val matches = search.search(query) { countryMenuByCategoryId[it.categoryId] == menuId }
            return matches.copy(items = organization.groupChannels(matches.items.asSequence()))
        }
        val theme = CatalogMenuIds.themeName(menuId)
        if (theme != null) {
            if (query.isBlank) return SearchCatalogResult(channelsByTheme[theme].orEmpty())
            val matches = search.search(query) { it.popcornCategory == theme }
            return matches.copy(items = stations(matches.items, LiveChannel::popcornCategory))
        }
        val categoryId = CatalogMenuIds.categoryId(menuId)
        if (categoryId != null) {
            if (query.isBlank) return SearchCatalogResult(channelsByCategory[categoryId].orEmpty())
            val matches = search.search(query) { it.categoryId == categoryId }
            return matches.copy(items = stations(matches.items, LiveChannel::categoryId))
        }
        if (query.isBlank) return SearchCatalogResult(allChannels)
        val matches = search.search(query)
        return matches.copy(items = organization.groupChannels(matches.items.asSequence()))
    }

    // Play the best feed in the selected bouquet or theme and keep all the station's Sources.
    private fun stations(channels: List<LiveChannel>, scope: (LiveChannel) -> String?): List<LiveChannel> =
        channels.asSequence().map { channel ->
            val group = organization.groupsByStreamId[channel.streamId] ?: return@map channel
            val source = group.variants.first { scope(it.channel) == scope(channel) }
            source.channel.copy(name = group.channel.name)
        }.distinctBy { it.streamId }.toList()
}
