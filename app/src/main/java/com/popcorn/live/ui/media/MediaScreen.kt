package com.popcorn.live.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TvCanvas
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun MediaScreen(
    section: AppSection,
    kind: MediaKind,
    state: MediaUiState,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onMenuItemSelected: (String) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSearchEverywhere: () -> Unit,
    onLanguageSelected: (String?) -> Unit,
    onRefresh: () -> Unit,
    onItemSelected: (MediaItem) -> Unit,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
    onFavoriteToggled: (MediaItem) -> Unit,
    onResumeSelected: (PlaybackProgress) -> Unit,
    onBackFromDetails: () -> Unit,
    onEpisodeSelected: (MediaItem, SeriesEpisode, Boolean) -> Unit,
    onSeasonSelected: (Int) -> Unit = {},
    onWatchedChanged: (String, Boolean) -> Unit = { _, _ -> },
    onRetryDetails: () -> Unit = {},
    openSeries: MediaItem? = state.selectedSeries,
    movieDetailsState: MovieDetailsUiState = MovieDetailsUiState(),
    onMoviePlay: (MediaItem, Boolean) -> Unit = { _, _ -> },
    onRetryMovieDetails: () -> Unit = {},
    onMovieListItemSelected: (MediaItem) -> Unit = onItemSelected,
    onPrepareBrowseOptions: () -> Unit = {},
    onFinishBrowseOptions: () -> Unit = {},
    onBrowseOptionsChanged: (MediaBrowseOptions) -> Unit = {},
    onBrowseResumeRailChanged: (Boolean) -> Unit = {},
    browseOptionsAvailable: Boolean = false,
    sourceShelfTitle: String? = null,
    startInResume: Boolean = false,
) {
    val page = LocalCatalogPage.current
    val screenStates = rememberSaveableStateHolder()
    val versions = state.movieVersions
    var resumeArea by rememberSaveable(sourceShelfTitle, startInResume) { mutableStateOf(startInResume) }
    val scope = listOf(sourceShelfTitle, state.selectedMenuItemId, state.selectedLanguage, state.searchQuery,
        resumeArea).joinToString("\n")
    LaunchedEffect(resumeArea, page.active) {
        if (page.active) onBrowseResumeRailChanged(resumeArea)
    }

    // Only a direct poster click supplies an origin. Never replay it after playback or a version change.
    var posterOrigin by remember { mutableStateOf<Rect?>(null) }
    var versionsFromPoster by rememberSaveable { mutableStateOf<Int?>(null) }
    var lastVersionId by rememberSaveable { mutableStateOf<Int?>(null) }
    var openEditions by remember { mutableStateOf(emptyList<MediaItem>()) }
    val editions = openEditions.ifEmpty { versions[versionsFromPoster].orEmpty() }
    val openingMovie = movieDetailsState.movie != null
    // Keep the catalog behind the expanding artwork until it covers the screen.
    val showCatalog = when (kind) {
        MediaKind.Movies -> editions.isEmpty() && (!openingMovie || posterOrigin != null)
        MediaKind.Series -> openSeries == null
    }
    if (showCatalog) {
        screenStates.SaveableStateProvider(section.name + scope) {
            key(scope) {
                MediaCatalog(
                    kind, state, resumeArea, { resumeArea = it }, selectedSection, onSectionSelected, onOpenSettings,
                    onMenuItemSelected, onLanguageSelected, onSearchEverywhere, onSearchChanged, onRefresh,
                    { item, bounds ->
                        if (kind == MediaKind.Series) {
                            onItemSelected(item)
                        } else if (item.id in versions) {
                            lastVersionId = item.id.takeIf { state.selectedLanguage != null || state.selectedCategoryId != null }
                            openEditions = versions.getValue(item.id)
                            versionsFromPoster = item.id
                        } else {
                            posterOrigin = bounds
                            onItemSelected(item)
                        }
                    },
                    { item, bounds ->
                        if (kind == MediaKind.Movies) posterOrigin = bounds
                        onMovieListItemSelected(item)
                    },
                    onFavoriteToggled,
                    onResumeSelected, loadFocusDetails,
                    covered = openingMovie || !page.active,
                    onPrepareBrowseOptions = onPrepareBrowseOptions,
                    onFinishBrowseOptions = onFinishBrowseOptions,
                    onBrowseOptionsChanged = onBrowseOptionsChanged,
                    browseOptionsAvailable = browseOptionsAvailable,
                    sourceShelfTitle = sourceShelfTitle,
                    startInResume = startInResume,
                )
            }
        }
    }
    movieDetailsState.movie?.let { movie ->
        key(movie.id) {
            var showVersions by rememberSaveable { mutableStateOf(false) }
            TvCanvas {
                MovieDetailsScreen(
                    movie = movie,
                    posterOrigin = posterOrigin,
                    onOpened = { posterOrigin = null },
                    isFavorite = movie.id in state.favoriteItemIds,
                    progress = state.progressByItemId[movie.id.toString()],
                    details = movieDetailsState.details,
                    isLoading = movieDetailsState.isLoading,
                    error = movieDetailsState.error,
                    watched = movieDetailsState.watched,
                    onPlay = { fromBeginning ->
                        val playable = movieDetailsState.details?.movie?.takeIf { it.id == movie.id }
                        onMoviePlay(playable?.copy(name = movie.name) ?: movie, fromBeginning)
                    },
                    onFavoriteToggled = { onFavoriteToggled(movie) },
                    onRetry = onRetryMovieDetails,
                    onBack = {
                        posterOrigin = null
                        onBackFromDetails()
                    },
                    versions = movieDetailsState.versions.ifEmpty { versions[movie.id].orEmpty() },
                    versionProgress = state.progressByItemId,
                    onChangeVersion = { edition ->
                        showVersions = false
                        if (versionsFromPoster != null) lastVersionId = edition.id
                        if (edition.id != movie.id) onItemSelected(edition)
                    },
                    onOpenVersions = { showVersions = true },
                    showVersions = showVersions,
                    onCloseVersions = { showVersions = false },
                    loadFocusDetails = loadFocusDetails,
                    related = movieDetailsState.related,
                    onRelated = onItemSelected,
                    returningToRelatedId = movieDetailsState.returningToRelatedId,
                )
            }
        }
        return
    }
    if (kind == MediaKind.Movies) {
        if (editions.isNotEmpty()) {
            screenStates.SaveableStateProvider("editions") {
                MovieVersionMenu(
                    movie = editions.first { it.id == versionsFromPoster },
                    versions = editions,
                    versionProgress = state.progressByItemId,
                    onSelect = { edition ->
                        lastVersionId = edition.id
                        onItemSelected(edition)
                    },
                    onBack = {
                        screenStates.removeState("editions")
                        openEditions = emptyList()
                        versionsFromPoster = null
                    },
                    selectedId = lastVersionId,
                    loadFocusDetails = loadFocusDetails,
                )
            }
            return
        }
        return
    }
    if (openSeries != null) {
        screenStates.SaveableStateProvider(openSeries.id) {
            TvCanvas {
                SeriesDetailsScreen(
                    series = openSeries,
                    state = if (state.selectedSeries?.id == openSeries.id) state else MediaUiState(isLoadingDetails = true),
                    onBack = {
                        screenStates.removeState(openSeries.id)
                        onBackFromDetails()
                    },
                    onEpisodeSelected = onEpisodeSelected, onSeasonSelected = onSeasonSelected,
                    onWatchedChanged = onWatchedChanged, onFavoriteToggled = onFavoriteToggled,
                    onRetry = onRetryDetails,
                )
            }
        }
    }
}

@Composable
internal fun BlockingMessage(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    isLoading: Boolean = false,
    movie: Boolean = false,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (isLoading) CircularProgressIndicator(color = TextPrimary, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
            Text(title, color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
            Text(message, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
            if (movie && actionLabel != null) {
                MovieAction(actionLabel, if (actionLabel == "Voir tout") Icons.Rounded.Search else Icons.Rounded.Refresh, onAction)
            } else if (actionLabel != null) TvActionButton(label = actionLabel, onClick = onAction)
        }
    }
}
