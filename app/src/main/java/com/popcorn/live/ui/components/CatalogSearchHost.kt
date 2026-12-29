package com.popcorn.live.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.ui.live.LiveUiState
import com.popcorn.live.ui.live.LiveViewModel
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.media.MediaViewModel
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.media.movieResume
import com.popcorn.live.ui.live.isSectionLabel
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogReleaseYear
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext

@Composable
internal fun CatalogSearchHost(
    originKind: CatalogSearchKind?,
    originMenu: String,
    originLabel: String,
    originLanguage: String?,
    filtered: Boolean,
    query: String,
    scope: ContextualSearchScope,
    focusState: CatalogSearchFocusState,
    liveViewModel: LiveViewModel,
    liveState: LiveUiState,
    movies: MediaViewModel,
    series: MediaViewModel,
    guides: Map<Int, LiveProgrammeGuide>,
    onQueryChange: (String) -> Unit,
    onScopeSelected: (ContextualSearchScope) -> Unit,
    onItemSelected: (ContextualSearchMatch) -> Unit,
    onBack: () -> Unit,
    mediaShelf: Boolean = false,
    shelfMatches: ((MediaItem) -> Boolean)? = null,
    filteredShelfMatches: ((MediaItem) -> Boolean)? = null,
    mediaKindScope: Boolean = false,
) {
    val moviesState by movies.uiState.collectAsStateWithLifecycle()
    val seriesState by series.uiState.collectAsStateWithLifecycle()
    val now = rememberProgrammeClock()
    val programmes by produceState(
        emptyList<ContextualSearchMatch.Live>(), liveState.allChannels, liveState.sourcesByStreamId, guides, now,
    ) {
        value = if (guides.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
            val channels = liveState.allChannels.filter { it.streamId in guides } +
                guides.keys.mapNotNull { id ->
                    liveState.sourcesByStreamId[id]?.firstOrNull { it.channel.streamId == id }?.channel
                }
            programmeSearchEntries(channels, guides, now)
        }
    }

    val originMedia = when (originKind) {
        CatalogSearchKind.Movies -> movies
        CatalogSearchKind.Series -> series
        else -> null
    }
    val originState = when (originKind) {
        CatalogSearchKind.Movies -> moviesState
        CatalogSearchKind.Series -> seriesState
        else -> null
    }
    val filteredIds = originState?.browseFilteredIds.takeUnless { originMenu == CatalogMenuIds.RESUME || !filtered }
    val liveFailed = liveState.blockingError != null && !liveState.isRefreshing
    // One source per catalogue and query, shared by every applicable count and the active tab.
    val queryScope = key(query) { rememberCoroutineScope() }
    val sources = remember(
        query, originKind, originMenu, originLanguage, filtered, filteredIds, liveFailed, mediaShelf, shelfMatches, filteredShelfMatches,
        programmes, liveState.favoriteChannelIds, liveViewModel, movies, series,
    ) {
        val live = liveViewModel.searchResults(query, CatalogMenuIds.ALL)
            .map { result -> result.copy(readFailed = liveFailed && result.items.isEmpty()) }
            .liveSearchMatches(query, programmes)
        fun search(model: MediaViewModel, menu: String) = model.contextualSearchResults(query, menu)
            .shareIn(queryScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)
        val allMovies = search(movies, CatalogMenuIds.ALL)
        val allSeries = search(series, CatalogMenuIds.ALL)
        fun section(model: MediaViewModel) = when {
            originMenu != CatalogMenuIds.ALL -> search(model, originMenu)
            model === movies -> allMovies
            else -> allSeries
        }
        buildMap {
            if (originMedia != null) {
                val section = section(originMedia).mediaSearchMatches()
                if (filtered) {
                    val matches = originMedia.contextualSearchResults(query, originMenu, originLanguage, filteredIds)
                    put(ContextualSearchScope.Filtered, mergeContextualSearchResults(query, listOf(matches.mediaSearchMatches())))
                }
                put(ContextualSearchScope.Section, mergeContextualSearchResults(query, listOf(section)))
            } else if (mediaShelf) {
                val shelves = listOf(section(movies), section(series))
                if (filtered && filteredShelfMatches != null) {
                    val filteredRows = shelves.map { it.mediaSearchMatches(shelfMatches, filteredShelfMatches) }
                    put(ContextualSearchScope.Filtered, mergeContextualSearchResults(query, filteredRows))
                }
                val allRows = shelves.map { it.mediaSearchMatches(shelfMatches) }
                put(ContextualSearchScope.Section, mergeContextualSearchResults(query, allRows))
            } else if (originKind == CatalogSearchKind.Live) {
                if (filtered) {
                    val categoryId = CatalogMenuIds.categoryId(originMenu)
                    val theme = CatalogMenuIds.themeName(originMenu)
                    val selectedProgrammes = programmes.filter { entry ->
                        when {
                            originMenu == CatalogMenuIds.FAVORITES -> liveState.favoriteSourceId(entry.channel.streamId) != null
                            categoryId != null -> entry.channel.categoryId == categoryId
                            theme != null -> entry.channel.popcornCategory == theme
                            else -> true
                        }
                    }
                    val matches = liveViewModel.searchResults(query, originMenu)
                        .map { result -> result.copy(readFailed = liveFailed && result.items.isEmpty()) }
                        .liveSearchMatches(query, selectedProgrammes)
                    put(ContextualSearchScope.Filtered, mergeContextualSearchResults(query, listOf(matches)))
                }
                put(ContextualSearchScope.Section, mergeContextualSearchResults(query, listOf(live)))
            }
            put(ContextualSearchScope.Everywhere, mergeContextualSearchResults(
                query, listOf(allMovies.mediaSearchMatches(), allSeries.mediaSearchMatches(), live),
            ))
        }
    }

    // Empty search uses real, already displayed rows. Never trigger a full catalogue read here.
    val suggestions = remember(
        query, originKind, originMenu, moviesState.moviePosters, seriesState.visibleItems,
        liveState.visibleChannels, liveState.allChannels, filtered, shelfMatches, filteredShelfMatches,
    ) {
        if (query.isNotBlank()) emptyMap() else {
            fun media(items: List<MediaItem>) = items.take(5).map(ContextualSearchMatch::Media)
            fun channels(items: List<LiveChannel>) = items.asSequence()
                .filterNot { it.isSectionLabel }.take(5).map { ContextualSearchMatch.Live(it) }.toList()
            val moviesPreview = media(moviesState.moviePosters)
            val seriesPreview = media(seriesState.visibleItems)
            val livePreview = channels(liveState.allChannels)
            val everywhere = (moviesPreview.take(1) + seriesPreview.take(1) + livePreview.take(2) +
                moviesPreview.drop(1) + seriesPreview.drop(1) + livePreview.drop(2)).take(5)
            val section = when (originKind) {
                CatalogSearchKind.Live -> livePreview
                CatalogSearchKind.Movies -> moviesPreview
                CatalogSearchKind.Series -> seriesPreview
                null -> (moviesPreview + seriesPreview).filter { shelfMatches?.invoke(it.item) != false }.take(5)
            }
            mapOf(
                ContextualSearchScope.Everywhere to everywhere,
                ContextualSearchScope.Section to section,
                ContextualSearchScope.Filtered to when {
                    originKind == CatalogSearchKind.Live -> channels(liveState.visibleChannels)
                    mediaShelf && filteredShelfMatches != null ->
                        section.filterIsInstance<ContextualSearchMatch.Media>().filter { filteredShelfMatches(it.item) }
                    else -> section
                },
            )
        }
    }

    ContextualCatalogSearchRoute(
        originKind = originKind ?: CatalogSearchKind.Live,
        originLabel = originLabel,
        query = query,
        scope = scope,
        sources = sources,
        focusState = focusState,
        itemRow = { entry ->
            when (entry) {
                is ContextualSearchMatch.Live -> {
                    val channel = entry.channel
                    val variants = liveState.sourcesByStreamId[channel.streamId].orEmpty()
                    val programme = entry.programme
                    val following = programme != null && programme.startAtMillis > now
                    CatalogSearchResult(
                        key = entry.key, title = entry.title, imageUrl = channel.streamIcon,
                        metadata = if (programme != null) {
                            listOf(channel.name, programmeTimeRange(programme), if (following) "À suivre" else "En cours")
                        } else listOfNotNull(
                            variants.size.takeIf { it > 1 }?.let { "$it sources" },
                            guides[channel.streamId]?.now(now)?.title,
                        ),
                        channelSources = variants,
                        kind = CatalogSearchKind.Live,
                        actionLabel = if (following) "Guide TV" else "Direct",
                    )
                }
                is ContextualSearchMatch.Media -> {
                    val item = entry.item
                    val presentation = mediaTitlePresentation(item.name, item.releaseDate)
                    val state = if (item.kind == MediaKind.Movies) moviesState else seriesState
                    CatalogSearchResult(
                        key = entry.key, title = presentation.title, imageUrl = item.posterUrl,
                        metadata = listOfNotNull(catalogReleaseYear(item.releaseDate), item.genre),
                        versionLabels = presentation.versionLabels,
                        resumePositionMillis = item.movieResume(moviesState.progressByItemId[item.id.toString()])?.positionMillis,
                        kind = entry.kind,
                        cardRevision = state.movieRevision ?: state.metadata.lastSuccessfulRefreshAt,
                    )
                }
            }
        },
        onQueryChange = onQueryChange,
        onScopeSelected = onScopeSelected,
        onRetry = {
            if (scope == ContextualSearchScope.Everywhere || originKind == CatalogSearchKind.Live) liveViewModel.refresh()
            if (mediaShelf || scope == ContextualSearchScope.Everywhere || originKind == CatalogSearchKind.Movies) movies.refresh()
            if (mediaShelf || scope == ContextualSearchScope.Everywhere || originKind == CatalogSearchKind.Series) series.refresh()
        },
        onItemSelected = onItemSelected,
        onBack = onBack,
        suggestions = suggestions,
        liveOrigin = originKind == CatalogSearchKind.Live,
        mediaKindScope = mediaKindScope,
    )
}
