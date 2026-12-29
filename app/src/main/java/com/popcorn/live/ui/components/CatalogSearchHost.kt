package com.popcorn.live.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.popcorn.live.ui.media.rememberMoviePreview
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogReleaseYear
import kotlinx.coroutines.flow.map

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
) {
    val moviesState by movies.uiState.collectAsStateWithLifecycle()
    val seriesState by series.uiState.collectAsStateWithLifecycle()
    val now = rememberProgrammeClock()
    val programmes = remember(liveState.allChannels, liveState.sourcesByStreamId, guides, now) {
        val channels = liveState.allChannels.filter { it.streamId in guides } +
            guides.keys.mapNotNull { id ->
                liveState.sourcesByStreamId[id]?.firstOrNull { it.channel.streamId == id }?.channel
            }
        programmeSearchEntries(channels, guides, now)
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
    val sources = remember(
        query, originKind, originMenu, originLanguage, filtered, filteredIds, liveFailed, mediaShelf, shelfMatches,
        programmes, liveState.favoriteChannelIds, liveViewModel, movies, series,
    ) {
        val live = liveViewModel.searchResults(query, CatalogMenuIds.ALL)
            .map { result -> result.copy(readFailed = liveFailed && result.items.isEmpty()) }
            .liveSearchMatches(query, programmes)
        val allMovies = movies.contextualSearchResults(query, CatalogMenuIds.ALL).mediaSearchMatches()
        val allSeries = series.contextualSearchResults(query, CatalogMenuIds.ALL).mediaSearchMatches()
        buildMap {
            if (originMedia != null) {
                val section = originMedia.contextualSearchResults(query, originMenu).mediaSearchMatches()
                if (filtered) {
                    val matches = originMedia.contextualSearchResults(query, originMenu, originLanguage, filteredIds)
                    put(ContextualSearchScope.Filtered, mergeContextualSearchResults(query, listOf(matches.mediaSearchMatches())))
                }
                put(ContextualSearchScope.Section, mergeContextualSearchResults(query, listOf(section)))
            } else if (mediaShelf) {
                val section = listOf(movies, series).map { source ->
                    source.contextualSearchResults(query, originMenu).mediaSearchMatches(shelfMatches)
                }
                put(ContextualSearchScope.Section, mergeContextualSearchResults(query, section))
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
            put(ContextualSearchScope.Everywhere, mergeContextualSearchResults(query, listOf(live, allMovies, allSeries)))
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
                        actionLabel = if (following) "Voir la chaîne en direct" else "Regarder",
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
        preview = { entry ->
            if (entry is ContextualSearchMatch.Media) {
                val viewModel = if (entry.item.kind == MediaKind.Movies) movies else series
                rememberMoviePreview(entry.item, null, null, viewModel::loadFocusDetails)
            } else null
        },
    )
}
