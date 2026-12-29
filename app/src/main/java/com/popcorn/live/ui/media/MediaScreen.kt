package com.popcorn.live.ui.media

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.R
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.TextPrimary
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
) {
    val page = LocalCatalogPage.current
    val screenStates = rememberSaveableStateHolder()
    val scope = "${state.selectedMenuItemId}\n${state.selectedLanguage.orEmpty()}\n${state.searchQuery}"
    val versions = state.movieVersions
    var resumeArea by rememberSaveable { mutableStateOf(true) }
    val browsingResume = resumeArea && state.resumeItems.isNotEmpty()
    LaunchedEffect(browsingResume, page.active) {
        if (page.active) onBrowseResumeRailChanged(browsingResume)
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
                )
            }
        }
    }
    movieDetailsState.movie?.let { movie ->
        key(movie.id) {
            var showVersions by rememberSaveable { mutableStateOf(false) }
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
            )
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

@Composable
internal fun MediaPoster(
    item: MediaItem?,
    progress: PlaybackProgress?,
    favorite: Boolean,
    onSelect: (Rect?) -> Unit,
    onFavoriteToggled: (() -> Unit)?,
    modifier: Modifier,
    opensVersions: Boolean = false,
    durationCaption: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val rawTitle = item?.name ?: progress?.title.orEmpty()
    val presentation = remember(rawTitle, item?.releaseDate) { mediaTitlePresentation(rawTitle, item?.releaseDate) }
    val movie = item?.kind == MediaKind.Movies
    val artworkScale by animateFloatAsState(
        targetValue = if (focused) PopcornMotion.ARTWORK_FOCUS_SCALE else 1f,
        animationSpec = tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing),
        label = "media-artwork-focus",
    )
    Column(
        modifier.fillMaxHeight().onFocusChanged { focused = it.isFocused }
            .semantics { if (movie && favorite && !opensVersions) stateDescription = "Dans ma liste" }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                role = Role.Button, onClick = { onSelect(bounds) },
                onClickLabel = if (opensVersions) "Voir les versions" else "Ouvrir la fiche",
                onLongClickLabel = if (favorite) "Retirer de ma liste" else "Ajouter à ma liste",
                onLongClick = onFavoriteToggled,
            ),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .border(3.dp, if (focused) CinemaFocus.copy(alpha = .24f) else Color.Transparent, RectangleShape)
                .padding(2.dp)
                .border(1.dp, if (focused) CinemaFocus else Color.Transparent, RectangleShape)
                .padding(2.dp).clip(RectangleShape).background(SurfaceHigh)
                .then(if (movie) Modifier.onGloballyPositioned { bounds = it.boundsInRoot() } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (movie) {
                Icon(painterResource(R.drawable.ic_movie_placeholder), null, Modifier.size(66.dp), tint = TextSecondary.copy(alpha = .7f))
            } else Text(
                presentation.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium,
                maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            val imageUrl = item?.posterUrl ?: progress?.imageUrl
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = artworkScale
                        scaleY = artworkScale
                    },
                )
            }
            if (favorite && !movie) {
                Icon(
                    Icons.Rounded.Star, contentDescription = "Dans ma liste", tint = MediaGold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(7.dp)
                        .background(Obsidian.copy(alpha = .75f), RoundedCornerShape(8.dp)).padding(4.dp).size(18.dp),
                )
            }
            if (!movie && presentation.versionLabels.isNotEmpty()) {
                Text(
                    presentation.versionLabels.joinToString(" · "),
                    color = TextPrimary, style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .background(Obsidian.copy(alpha = .88f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            if (progress != null) {
                val line = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                if (movie) MovieProgressLine(progress, line) else MediaProgressLine(progress, line)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val edition = if (movie && !opensVersions) presentation.movieEditionLabel() else null
            Text(
                if (movie) presentation.movieTitleWithoutYear() else presentation.title,
                color = TextPrimary,
                fontWeight = if (focused) FontWeight.Bold else null,
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (edition != null) {
                Text(
                    " · $edition", Modifier.widthIn(max = 74.dp), style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (durationCaption != null) {
            Text(
                durationCaption, color = TextSecondary, style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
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
