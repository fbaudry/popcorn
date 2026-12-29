package com.popcorn.live.ui.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieAnchor
import com.popcorn.live.catalog.MovieCursor
import com.popcorn.live.catalog.MovieIndexBuilder
import com.popcorn.live.catalog.MovieList
import com.popcorn.live.catalog.MoviePage
import com.popcorn.live.catalog.MoviePages
import com.popcorn.live.catalog.PageNavigation
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.catalog.SearchCatalogResult
import com.popcorn.live.catalog.SeriesDetails
import com.popcorn.live.catalog.SeriesPages
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.catalog.SearchableCatalog
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.catalogLanguageLabels
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.user.toLibraryItemKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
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
    private val firstOpen: Deferred<Unit>? = null,
) : ViewModel() {
    private val selectedMenuItemId = MutableStateFlow(CatalogMenuIds.ALL)
    private val searchQuery = MutableStateFlow("")
    private val selectedLanguage = MutableStateFlow<String?>(null)
    private val isRefreshing = MutableStateFlow(false)
    private val selectedSeries = MutableStateFlow<MediaItem?>(null)
    // Opening or closing a result cannot wait for the catalogue index or a network request.
    val openSeries = selectedSeries.asStateFlow()
    private val seriesDetails = MutableStateFlow<SeriesDetails?>(null)
    private val isLoadingDetails = MutableStateFlow(false)
    private val detailsError = MutableStateFlow<String?>(null)
    private val selectedSeason = MutableStateFlow<Int?>(null)
    private val lastPlayedEpisodeId = MutableStateFlow<String?>(null)
    private var detailsJob: Job? = null
    private var refreshJob: Job? = null
    private var detailsRequestId = 0L
    private val focusDetails = LinkedHashMap<Int, MediaFocusDetails>()
    private var focusDetailsRevision: Long? = null
    // Room removes completed movie resumes. Keep observed completions within this profile session.
    private val movieCompletions = MutableStateFlow<Set<String>>(emptySet())
    internal val completedMovies = movieCompletions.asStateFlow()

    internal fun onMovieEnded(id: Int) {
        if (kind == MediaKind.Movies) movieCompletions.update { it + id.toString() }
    }

    private val browsePrepared = MutableStateFlow(false)
    private val browseOptions = MutableStateFlow(MediaBrowseOptions())
    private val browseRuntimes = MutableStateFlow(BrowseRuntimes(null, emptyMap()))
    internal var isBrowsingResume = false
        private set

    internal fun setBrowseResumeRail(browsing: Boolean) {
        isBrowsingResume = browsing
    }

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
        lastPlayedEpisodeId,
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
            lastPlayedEpisodeId = values[9] as String?,
        )
    }

    private val catalogItems = flow {
        var preview = repository.cachedPreview(kind, INITIAL_CARD_COUNT)
        if (preview.isNotEmpty()) emit(MediaCatalogItems(preview, isPreview = true))
        // Opening the section or its search tab starts the much larger title scan.
        firstOpen?.await()
        repository.observeItems(kind).collect { read ->
            if (!read.failed) preview = emptyList()
            val usePreview = read.failed && read.items.isEmpty() && preview.isNotEmpty()
            emit(MediaCatalogItems(if (usePreview) preview else read.items, isPreview = usePreview, readFailed = read.failed))
        }
    }.distinctUntilChanged()

    private val catalog = combine(
        repository.categories(kind).distinctUntilChanged(),
        catalogItems,
        ::MediaCatalogIndex,
    ).flowOn(dispatcher).shareIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    private val legacyState = combine(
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
    }.flowOn(dispatcher)

    private val moviePages = repository.moviePages.takeIf { kind == MediaKind.Movies }
    private val seriesPages = repository.seriesPages.takeIf { kind == MediaKind.Series }
    private val retryPages = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun movieStates(pages: MoviePages): Flow<MediaUiState> {
        val filters = combine(selectedMenuItemId, selectedLanguage, searchQuery, ::MovieFilters)
        val progress = userLibraryRepository.progress(LibraryItemKind.Movies).distinctUntilChanged()
        var languageSelection: Triple<Long, String, Set<Int>>? = null
        var allowedResumes: Set<Int> = emptySet()
        // Keep only the selected ID and its rank per category. Leaving a grid closes its page reader.
        val cursors = mutableMapOf<MovieFilters, MovieCursor>()
        return filters.flatMapLatest { filter ->
            val cursor = if (filter.query.isBlank()) cursors.getOrPut(filter) { MovieCursor() } else MovieCursor()
            val input = combine(
                pages.revisions, userLibraryRepository.favorites(LibraryItemKind.Movies).distinctUntilChanged(), retryPages,
            ) { revision, favorites, _ -> revision to favorites }
            input.flatMapLatest request@ { (revision, favorites) ->
                if (!revision.ready && revision.hasCache) return@request legacyState
                if (!revision.ready) return@request combine(repository.metadata(kind), progress) { metadata, entries ->
                    MediaUiState(
                        menuItems = mediaMenuItems(emptyList()),
                        selectedMenuItemId = filter.menu,
                        resumeItems = entries.sortedByDescending { it.updatedAtMillis }.distinctBy { it.itemId },
                        progressByItemId = entries.associateBy { it.itemId },
                        blockingError = metadata.lastRefreshError,
                    )
                }
                flow {
                    if (firstOpen?.isCompleted == false) {
                        val preview = repository.cachedPreview(kind, INITIAL_CARD_COUNT)
                        if (preview.isNotEmpty()) emit(MediaUiState(visibleItems = preview, isCatalogPreview = true))
                        firstOpen.await()
                        // Home can select a category in the same frame that unlocks this reader.
                        if (selectedMenuItemId.value != filter.menu) return@flow
                    }
                    val categories = repository.categories(kind).first()
                    val menu = mediaMenuItems(categories)
                    val selected = filter.menu.takeIf { id -> menu.any { it.id == id } } ?: CatalogMenuIds.ALL
                    val category = CatalogMenuIds.categoryId(selected)
                    val languages = pages.languages().sortedBy(::mediaLanguageLabel)
                    val language = filter.language?.takeIf { it in languages }
                    val ids = favorites.mapNotNull(String::toIntOrNull).toSet()
                    val query = CatalogSearchQuery(filter.query)
                    // Playback ticks decorate the current pages without reopening their readers.
                    val history = progress.map { entries ->
                        if (language != null) {
                            val resumeIds = entries.mapNotNull { it.itemId.toIntOrNull() }.toSet()
                            val selection = Triple(revision.number, language, resumeIds)
                            if (selection != languageSelection) {
                                allowedResumes = pages.inLanguage(language, resumeIds.toList())
                                languageSelection = selection
                            }
                        }
                        val resumes = entries.sortedByDescending { it.updatedAtMillis }.distinctBy { it.itemId }.filter {
                            query.matches(it.title) && (language == null || it.itemId.toIntOrNull() in allowedResumes)
                        }
                        entries.associateBy { it.itemId } to resumes
                    }
                    val base = MovieScope(revision.number, category, language, query = filter.query)
                    val filtered = if (selected == CatalogMenuIds.FAVORITES) base.copy(ids = ids) else base
                    val suggestions = if (!query.isBlank && selected != CatalogMenuIds.RESUME) {
                        movieSuggestions(pages.open(filtered))
                    } else emptyList()
                    val shelf = if (selected == CatalogMenuIds.RESUME) flowOf(null) else {
                        cursor.windows(pages.open(filtered.copy(groupEditions = selected != CatalogMenuIds.FAVORITES)))
                    }
                    emitAll(combine(shelf, history) { main, (positions, resumes) ->
                        val cards = main?.items.orEmpty()
                        MediaUiState(
                            categories = categories, menuItems = menu,
                            selectedMenuItemId = selected, selectedCategoryId = category,
                            languageChoices = languages, selectedLanguage = language,
                            searchQuery = filter.query, isApproximateSearch = main?.approximate == true,
                            searchSuggestions = if (selected == CatalogMenuIds.RESUME && !query.isBlank) {
                                searchSuggestions(query, resumes.asSequence().map { it.title })
                            } else suggestions,
                            visibleItems = cards, moviePosters = cards, movieVersions = main?.versions.orEmpty(),
                            movieRevision = revision.number, movieNavigation = main?.navigation,
                            favoriteItemIds = ids,
                            progressByItemId = positions, resumeItems = resumes,
                        )
                    })
                }.catch { failure ->
                    if (failure !is Exception || failure is CancellationException) throw failure
                    emit(MediaUiState(catalogReadFailed = true, blockingError = "Le catalogue enregistré n’a pas pu être lu."))
                }
            }
        }.combine(repository.metadata(kind)) { state, metadata -> state.copy(metadata = metadata) }
            .combine(isRefreshing) { state, refreshing -> state.copy(isRefreshing = refreshing) }
    }

    private suspend fun movieSuggestions(list: MovieList): List<String> {
        val titles = linkedMapOf<String, String>()
        var anchor: MovieAnchor? = null
        while (titles.size < MAX_SEARCH_SUGGESTIONS) {
            val page = list.page(anchor, if (anchor == null) 0 else 1) ?: break
            for (item in page.items) {
                val title = catalogDisplayTitle(item.name)
                titles.getOrPut(title.lowercase()) { title }
                if (titles.size == MAX_SEARCH_SUGGESTIONS) break
            }
            if (!page.next) break
            anchor = MovieAnchor(page.items.last().id, page.start + page.items.lastIndex)
        }
        return titles.values.toList()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun seriesStates(pages: SeriesPages): Flow<MediaUiState> {
        val cursors = mutableMapOf<String, MovieCursor>()
        val inputs = combine(
            repository.categoryRevision(kind),
            userLibraryRepository.favorites(LibraryItemKind.Series).distinctUntilChanged(), retryPages,
        ) { revision, favorites, _ -> revision to favorites.mapNotNull(String::toIntOrNull).toSet() }
        val filters = combine(selectedMenuItemId, selectedLanguage, searchQuery, ::MovieFilters)
        return filters.flatMapLatest { filter ->
            // The compact series index has no language or search columns. Only an explicit
            // search or language selection needs the full title projection.
            if (filter.language != null || filter.query.isNotBlank()) return@flatMapLatest legacyState
            val cursor = cursors.getOrPut(filter.menu) { MovieCursor() }
            val grid = inputs.flatMapLatest request@ { (revision, favorites) ->
                if (revision == 0L && repository.metadata(kind).first().lastSuccessfulRefreshAt != null) {
                    return@request legacyState
                }
                flow {
                    if (firstOpen?.isCompleted == false) {
                        val preview = repository.cachedPreview(kind, INITIAL_CARD_COUNT)
                        if (preview.isNotEmpty()) emit(MediaUiState(visibleItems = preview, isCatalogPreview = true))
                        firstOpen.await()
                        // Home can select a category in the same frame that unlocks this reader.
                        if (selectedMenuItemId.value != filter.menu) return@flow
                    }
                    val categories = repository.categories(kind).first()
                    val menu = mediaMenuItems(categories)
                    val selected = filter.menu.takeIf { id -> menu.any { it.id == id } } ?: CatalogMenuIds.ALL
                    val category = CatalogMenuIds.categoryId(selected)
                    val shelf = if (revision == 0L || selected == CatalogMenuIds.RESUME) flowOf(null) else {
                        val ids = favorites.takeIf { selected == CatalogMenuIds.FAVORITES }
                        cursor.windows(pages.openSeries(revision, category, ids))
                    }
                    emitAll(shelf.map { window ->
                        MediaUiState(
                            categories = categories, menuItems = menu, favoriteItemIds = favorites,
                            selectedMenuItemId = selected, selectedCategoryId = category,
                            visibleItems = window?.items.orEmpty(), movieNavigation = window?.navigation,
                            movieRevision = revision.takeIf { it > 0 },
                        )
                    })
                }.catch { failure ->
                    if (failure !is Exception || failure is CancellationException) throw failure
                    emit(MediaUiState(catalogReadFailed = true, blockingError = "Le catalogue enregistré n’a pas pu être lu."))
                }
            }
            // Episode changes and playback ticks must not reopen the grid or reset its cursor.
            combine(
                grid, repository.metadata(kind), userLibraryRepository.progress(LibraryItemKind.Series),
                userLibraryRepository.watchedEpisodeIds(), controls,
            ) { state, metadata, progress, watched, controls ->
                state.copy(
                    metadata = metadata, isRefreshing = controls.isRefreshing,
                    resumeItems = progress.sortedByDescending { it.updatedAtMillis }.distinctBy { it.parentId ?: it.itemId },
                    progressByItemId = progress.associateBy { it.itemId },
                    blockingError = state.blockingError ?: metadata.lastRefreshError.takeIf { state.movieRevision == null },
                ).withSeriesDetails(controls, progress, watched)
            }
        }
    }

    private val primaryState = (moviePages?.let(::movieStates) ?: seriesPages?.let(::seriesStates) ?: legacyState)
        .flowOn(dispatcher).shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)

    private fun MediaUiState.browseScope(): MovieScope? {
        val revision = movieRevision ?: return null
        if (searchQuery.isNotBlank() || selectedMenuItemId == CatalogMenuIds.RESUME) return null
        val library = selectedMenuItemId == CatalogMenuIds.FAVORITES
        return MovieScope(revision, selectedCategoryId, selectedLanguage, favoriteItemIds.takeIf { library }, groupEditions = !library)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun browseSource(): Flow<BrowseInput> {
        // Facets and alternate orders apply to the entire selection, never just the current window.
        val pages = moviePages ?: return legacyState.map { BrowseInput(it) }
        return primaryState.map { it.browseScope() }.distinctUntilChanged().flatMapLatest { scope ->
            flow {
                val snapshot = try {
                    scope?.let { pages.browseSnapshot(it) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (snapshot == null) {
                    emitAll(legacyState.map { BrowseInput(it) })
                } else {
                    emitAll(primaryState.filter { it.browseScope() == scope }.map { current ->
                        BrowseInput(
                            current.copy(
                                visibleItems = snapshot.items, moviePosters = emptyList(),
                                movieNavigation = null, movieVersions = snapshot.versions,
                            ),
                            snapshot.titleKeys,
                        )
                    }.distinctUntilChanged())
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun refinedStates(): Flow<MediaUiState?> {
        val history = if (kind == MediaKind.Series) userLibraryRepository.watchedSeriesIds() else completedMovies
        val source = browseSource()
        val needsFacets = combine(browsePrepared, browseOptions) { open, options ->
            open || options != MediaBrowseOptions()
        }.distinctUntilChanged()
        return needsFacets.flatMapLatest { prepared ->
            if (!prepared) return@flatMapLatest flowOf(null)
            var indexedItems: List<MediaItem>? = null
            var index = MediaBrowseIndex(emptyList())
            combine(source, browseOptions, history, browseRuntimes) { input, options, watched, runtimes ->
                val state = input.state
                if (state.isCatalogPreview || (state.catalogReadFailed && state.visibleItems.isEmpty())) {
                    return@combine null
                }
                if (state.visibleItems !== indexedItems) {
                    indexedItems = state.visibleItems
                    val groups = if (state.selectedMenuItemId == CatalogMenuIds.FAVORITES) emptyMap() else state.movieVersions
                    index = MediaBrowseIndex(state.visibleItems, groups, input.titleKeys)
                }
                val viewed = watched?.let { seen ->
                    buildSet {
                        seen.mapNotNullTo(this, String::toIntOrNull)
                        state.resumeItems.mapNotNullTo(this) { (it.parentId ?: it.itemId).toIntOrNull() }
                    }
                }
                val durations = buildMap {
                    if (state.metadata.lastSuccessfulRefreshAt == runtimes.refreshedAt) putAll(runtimes.byId)
                    for (progress in state.resumeItems) {
                        val id = (progress.parentId ?: progress.itemId).toIntOrNull() ?: continue
                        movieRuntimeMillis(progress, get(id))?.let { put(id, it) }
                    }
                }
                val selection = index.select(options, durations, viewed) { items ->
                    if (kind == MediaKind.Movies && state.selectedMenuItemId != CatalogMenuIds.FAVORITES) {
                        movieDiscoveryPosters(items, state.movieVersions)
                    } else items
                }
                state.copy(
                    moviePosters = selection.items,
                    browseOptions = options,
                    browseFacets = selection.facets,
                    browseFilteredIds = selection.filteredIds,
                )
            }
        }
    }

    private fun MediaUiState.titleRevision(options: MediaBrowseOptions): Long? =
        movieRevision?.takeIf {
            options == TITLE_ORDER && selectedMenuItemId == CatalogMenuIds.ALL && selectedLanguage == null &&
                searchQuery.isBlank() && (movieNavigation?.total ?: 0) > 1_000
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun titlePreview(): Flow<Pair<Long, MoviePage>?> {
        val pages = moviePages ?: return flowOf(null)
        return combine(primaryState, browseOptions) { state, options -> state.titleRevision(options) }
            .distinctUntilChanged().mapLatest { revision ->
                if (revision == null) return@mapLatest null
                try {
                    pages.initialAlphabeticalPage(revision)?.let { revision to it }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null // The complete projection still runs and remains authoritative.
                }
            }
    }

    val uiState = combine(primaryState, refinedStates(), titlePreview(), browseOptions) { primary, refined, preview, options ->
        val sameScope = refined != null && refined.selectedMenuItemId == primary.selectedMenuItemId &&
            refined.selectedLanguage == primary.selectedLanguage && refined.searchQuery == primary.searchQuery &&
            (refined.movieRevision == null || refined.movieRevision == primary.movieRevision)
        when {
            sameScope && refined.browseOptions == options -> {
                if (options == MediaBrowseOptions()) primary.copy(
                    browseFacets = refined.browseFacets, languageChoices = refined.languageChoices,
                )
                else refined.copy(movieRevision = primary.movieRevision, isRefreshing = primary.isRefreshing)
            }
            preview != null && preview.first == primary.titleRevision(options) -> {
                val page = preview.second
                primary.copy(
                    moviePosters = page.items, visibleItems = page.items, movieVersions = page.versions,
                    browseOptions = options,
                    browseFacets = refined?.takeIf { sameScope && it.browseOptions == MediaBrowseOptions() }?.browseFacets,
                    // Navigation beyond this page remains pending until the full sorted list arrives.
                    movieNavigation = PageNavigation(0, checkNotNull(primary.movieNavigation).total, false, true, false) { _, _ -> },
                )
            }
            sameScope && options != MediaBrowseOptions() && refined.browseOptions != MediaBrowseOptions() ->
                refined.copy(movieRevision = primary.movieRevision, isRefreshing = primary.isRefreshing)
            else -> primary
        }
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, MediaUiState())

    internal fun prepareBrowseOptions() {
        // Use the information already read for this revision. Looking at a filter never fetches a detail.
        val state = uiState.value
        val revision = state.movieRevision ?: state.metadata.lastSuccessfulRefreshAt
        val cachedTimes = if (revision == focusDetailsRevision) {
            focusDetails.mapNotNull { (id, details) -> movieRuntimeMillis(null, details.durationMillis)?.let { id to it } }.toMap()
        } else emptyMap()
        browseRuntimes.value = BrowseRuntimes(state.metadata.lastSuccessfulRefreshAt, cachedTimes)
        browsePrepared.value = true
    }

    internal fun finishBrowseOptions() {
        browsePrepared.value = false
    }

    internal fun setBrowseOptions(options: MediaBrowseOptions) {
        browseOptions.value = options
    }

    init {
        viewModelScope.launch {
            firstOpen?.await()
            refresh(silent = true)
        }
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

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun searchResults(
        text: String,
        menuId: String,
        language: String?,
        restoreId: Int? = null,
    ): Flow<SearchCatalogResult<MediaItem>> {
        val pages = moviePages ?: return legacySearch(text, menuId, language)
        if (CatalogSearchQuery(text).isBlank) return flowOf(SearchCatalogResult(emptyList()))
        val cursor = MovieCursor(restoreId?.let { MovieAnchor(it, 0) })
        val allowed = when (menuId) {
            CatalogMenuIds.FAVORITES -> userLibraryRepository.favorites(LibraryItemKind.Movies)
                .map { entries -> entries.mapNotNull(String::toIntOrNull).toSet() }
            CatalogMenuIds.RESUME -> userLibraryRepository.progress(LibraryItemKind.Movies)
                .map { entries -> entries.mapNotNull { it.itemId.toIntOrNull() }.toSet() }
            else -> flowOf(null)
        }
        return combine(pages.revisions, allowed.distinctUntilChanged(), retryPages) { revision, ids, _ -> revision to ids }
            .flatMapLatest { (revision, ids) ->
                if (!revision.ready) return@flatMapLatest if (revision.hasCache) {
                    legacySearch(text, menuId, language)
                } else flowOf(SearchCatalogResult<MediaItem>(emptyList()))
                flow {
                    val scope = MovieScope(revision.number, CatalogMenuIds.categoryId(menuId), language, ids, text)
                    val list = pages.open(scope)
                    cursor.windows(list).collect { window ->
                        emit(SearchCatalogResult(window.items, list.approximate, window.navigation))
                    }
                }.catch { failure ->
                    if (failure !is Exception || failure is CancellationException) throw failure
                    emit(SearchCatalogResult(emptyList(), readFailed = true))
                }
            }.flowOn(dispatcher)
    }

    internal fun contextualSearchResults(
        text: String,
        menuId: String,
        language: String? = null,
        filteredIds: Set<Int>? = null,
    ): Flow<SearchCatalogResult<MediaItem>> {
        if (CatalogSearchQuery(text).isBlank) return flowOf(SearchCatalogResult(emptyList()))
        return legacySearch(text, menuId, language, filteredIds)
    }

    private fun legacySearch(
        text: String,
        menuId: String,
        language: String?,
        filteredIds: Set<Int>? = null,
    ): Flow<SearchCatalogResult<MediaItem>> = combine(
        // Wait for a complete read or a failure before searching.
        catalog.filterNot { it.isPreview && !it.readFailed },
        userLibraryRepository.favorites(kind.toLibraryItemKind()),
        userLibraryRepository.progress(kind.toLibraryItemKind()),
    ) { index, favorites, progress ->
        val query = CatalogSearchQuery(text)
        val results = if (query.isBlank || index.isPreview) {
            SearchCatalogResult(emptyList())
        } else if (menuId == CatalogMenuIds.RESUME) {
            val ids = progress.mapNotNull { item ->
                (if (kind == MediaKind.Series) item.parentId else item.itemId)?.toIntOrNull()
            }.toSet()
            index.search.search(query) {
                it.id in ids && (filteredIds == null || it.id in filteredIds) && index.matchesLanguage(it.id, language)
            }
        } else {
            searchCatalog(index, query, menuId, language, favorites.mapNotNull(String::toIntOrNull).toSet(), filteredIds)
        }
        results.copy(readFailed = index.readFailed && results.items.isEmpty())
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
                retryPages.update { it + 1 }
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
        val state = uiState.value
        val revision = state.movieRevision ?: state.metadata.lastSuccessfulRefreshAt
        if (revision != focusDetailsRevision) {
            focusDetails.clear()
            focusDetailsRevision = revision
        }
        val resumeId = if (item.kind == MediaKind.Series) {
            val seriesId = item.id.toString()
            state.resumeItems.firstOrNull { it.parentId == seriesId }?.itemId
        } else null
        focusDetails[item.id]?.takeIf { it.resumeEpisode?.id == resumeId }?.let { return it }
        val details = try {
            withContext(dispatcher) {
                when (item.kind) {
                    MediaKind.Movies -> repository.movieDetails(item).let {
                        MediaFocusDetails(
                            it.movie.plot, it.movie.releaseDate, it.movie.genre, it.backdropUrl,
                            movieDurationLabel(it.durationMillis),
                            durationMillis = it.durationMillis,
                        )
                    }
                    MediaKind.Series -> repository.seriesDetails(item).let { details ->
                        val resume = resumeId?.let { id -> details.episodes.firstOrNull { it.id == id } }
                        val episode = if (resumeId == null) details.episodes.firstOrNull() else resume
                        val millis = episode?.durationSeconds?.takeIf { it in 120..(Long.MAX_VALUE / 1_000L) }?.times(1_000L)
                        MediaFocusDetails(
                            details.plot, details.releaseDate, details.genre, details.backdropUrl,
                            duration = movieDurationLabel(millis)?.let { "Ép. $it" },
                            durationMillis = millis, resumeEpisode = resume,
                        )
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        val current = uiState.value
        if (revision != (current.movieRevision ?: current.metadata.lastSuccessfulRefreshAt)) return null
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
        lastPlayedEpisodeId.value = null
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

    fun onEpisodePlaying(episode: SeriesEpisode) {
        val details = seriesDetails.value ?: return
        if (details.episodes.none { it.id == episode.id }) return
        selectedSeason.value = episode.season
        lastPlayedEpisodeId.value = episode.id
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
        val requestId = ++detailsRequestId
        detailsJob?.cancel()
        isLoadingDetails.value = true
        detailsJob = viewModelScope.launch {
            val series = withContext(dispatcher) {
                progress.parentId?.toIntOrNull()?.let { repository.itemIfReadable(kind, it) }
            }
            if (detailsRequestId != requestId) return@launch
            detailsJob = null
            if (series != null) {
                onSeriesSelected(series)
            } else {
                isLoadingDetails.value = false
                onMissingSeries()
            }
        }
    }

    fun clearSeriesSelection() {
        detailsRequestId++
        detailsJob?.cancel()
        detailsJob = null
        selectedSeries.value = null
        selectedSeason.value = null
        lastPlayedEpisodeId.value = null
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
            catalog.isPreview && (selectedMenuId != CatalogMenuIds.ALL || !query.isBlank || language != null) ->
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
            moviePosters = when {
                kind != MediaKind.Movies || selectedMenuId == CatalogMenuIds.FAVORITES -> visibleItems
                visibleItems === items -> catalog.moviePosters
                else -> movieDiscoveryPosters(visibleItems, catalog.movieVersions)
            },
            isCatalogPreview = catalog.isPreview,
            favoriteItemIds = favoriteItemIds,
            movieVersions = if (kind == MediaKind.Movies) catalog.movieVersions else emptyMap(),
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
                catalog.readFailed && (items.isEmpty() || (catalog.isPreview && visibleItems.isEmpty())) ->
                    "Le catalogue enregistré n’a pas pu être lu."
                categories.isEmpty() && items.isEmpty() -> metadata.lastRefreshError
                else -> null
            },
        ).withSeriesDetails(controls, progress, watchedEpisodeIds)
    }

    private fun MediaUiState.withSeriesDetails(
        controls: MediaControls,
        progress: List<PlaybackProgress>,
        watchedEpisodeIds: Set<String>,
    ): MediaUiState {
        if (kind != MediaKind.Series) return this
        return copy(
            selectedSeries = controls.selectedSeries,
            lastPlayedEpisodeId = controls.lastPlayedEpisodeId,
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
        filteredIds: Set<Int>? = null,
    ): SearchCatalogResult<MediaItem> {
        if (menuId == CatalogMenuIds.ALL && language == null && filteredIds == null) return catalog.search.search(query)
        val categoryId = CatalogMenuIds.categoryId(menuId)
        return catalog.search.search(query) { item ->
            val inMenu = when {
                menuId == CatalogMenuIds.FAVORITES -> item.id in favorites
                categoryId != null -> item.categoryId == categoryId
                else -> true
            }
            inMenu && (filteredIds == null || item.id in filteredIds) && catalog.matchesLanguage(item.id, language)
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
                title = "Ma liste",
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
                title = category.name.ifBlank { "Sans nom" },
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
        val TITLE_ORDER = MediaBrowseOptions(order = MediaBrowseOrder.Title)
        const val INITIAL_CARD_COUNT = 40
        const val MAX_SEARCH_SUGGESTIONS = 6
    }
}

class MoviesViewModel(
    repository: MediaCatalogRepository,
    userLibraryRepository: UserLibraryRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    firstOpen: Deferred<Unit>? = null,
) : MediaViewModel(MediaKind.Movies, repository, userLibraryRepository, dispatcher, firstOpen)

class SeriesViewModel(
    repository: MediaCatalogRepository,
    userLibraryRepository: UserLibraryRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    firstOpen: Deferred<Unit>? = null,
) : MediaViewModel(MediaKind.Series, repository, userLibraryRepository, dispatcher, firstOpen)

private data class MovieFilters(val menu: String, val language: String?, val query: String)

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
    val lastPlayedEpisodeId: String?,
)

private data class MediaCatalogItems(
    val items: List<MediaItem>,
    val isPreview: Boolean,
    val readFailed: Boolean = false,
)

private class MediaCatalogIndex(val categories: List<MediaCategory>, catalog: MediaCatalogItems) {
    val isPreview = catalog.isPreview
    val readFailed = catalog.readFailed
    val search = SearchableCatalog(catalog.items, MediaItem::name)
    private val categoryLanguages = categories.associate { category ->
        category.id to catalogLanguageLabels(category.name).mapNotNull(::mediaLanguageCode)
    }
    // Parse a movie's language and edition in the same pass over the catalogue.
    // Unfiltered searches can run while the menus are being prepared.
    private val labels by lazy {
        val movies = MovieIndexBuilder(categories)
        val languages = buildMap {
            for (item in search.items) {
                val codes = if (item.kind == MediaKind.Movies) {
                    movies.add(item)
                } else {
                    val tags = if ("VF" in item.name || "VOSTFR" in item.name || "MULTI" in item.name) {
                        mediaTitlePresentation(item.name, item.releaseDate).versionLabels
                    } else catalogLanguageLabels(item.name)
                    tags.mapNotNull(::mediaLanguageCode).ifEmpty { categoryLanguages[item.categoryId].orEmpty() }
                }
                if (codes.isNotEmpty()) put(item.id, codes)
            }
        }
        val versions = buildMap {
            val byId by lazy { search.items.associateBy { it.id } }
            for (group in movies.groups()) {
                val editions = group.map(byId::getValue)
                group.forEach { put(it, editions) }
            }
        }
        CatalogLabels(languages, versions)
    }
    val movieVersions get() = labels.versions
    val moviePosters by lazy { movieDiscoveryPosters(search.items, movieVersions) }
    val languageChoices by lazy {
        labels.languages.values.asSequence().flatten().distinct().sortedBy(::mediaLanguageLabel).toList()
    }

    fun matchesLanguage(itemId: Int?, language: String?): Boolean =
        language == null || (itemId != null && language in labels.languages[itemId].orEmpty())

    private data class CatalogLabels(
        val languages: Map<Int, List<String>>,
        val versions: Map<Int, List<MediaItem>>,
    )
}

private data class BrowseInput(val state: MediaUiState, val titleKeys: Map<Int, String> = emptyMap())

private data class BrowseRuntimes(val refreshedAt: Long?, val byId: Map<Int, Long>)
