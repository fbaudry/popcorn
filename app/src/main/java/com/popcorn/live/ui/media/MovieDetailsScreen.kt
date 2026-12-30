package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MovieDetails
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun MovieDetailsScreen(
    movie: MediaItem,
    isFavorite: Boolean,
    progress: PlaybackProgress? = null,
    details: MovieDetails? = null,
    isLoading: Boolean = false,
    error: String? = null,
    onPlay: (fromBeginning: Boolean) -> Unit,
    onFavoriteToggled: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    posterOrigin: Rect? = null,
    onOpened: () -> Unit = {},
    watched: Boolean = false,
    versions: List<MediaItem> = emptyList(),
    versionProgress: Map<String, PlaybackProgress> = emptyMap(),
    onChangeVersion: (MediaItem) -> Unit = {},
    onOpenVersions: () -> Unit = {},
    showVersions: Boolean = false,
    onCloseVersions: () -> Unit = {},
    related: List<MediaItem> = emptyList(),
    onRelated: (MediaItem) -> Unit = {},
    returningToRelatedId: Int? = null,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
) {
    // The full-size backdrop covers the grid immediately. Drop the hidden grid before animating.
    LaunchedEffect(movie.id) { if (posterOrigin != null) onOpened() }
    val enriched = details?.takeIf { it.movie.id == movie.id }
    val display = enriched?.movie ?: movie
    val hasVersions = versions.any { it.id != movie.id }
    var returnToVersions by remember(movie.id) { mutableStateOf(false) }
    if (showVersions && versions.isNotEmpty()) {
        MovieVersionMenu(
            movie, versions, versionProgress, onChangeVersion,
            onBack = { returnToVersions = true; onCloseVersions() },
            selectedId = movie.id, backdropUrl = enriched?.backdropUrl, loadFocusDetails = loadFocusDetails,
        )
        return
    }

    val releaseDate = display.releaseDate ?: movie.releaseDate
    val presentation = remember(movie.name, releaseDate) { mediaTitlePresentation(movie.name, releaseDate) }
    val title = if (releaseDate == null) presentation.movieTitleWithoutYear() else presentation.title
    val plot = (display.plot ?: movie.plot)?.takeIf(String::isNotBlank)
    val resume = movie.movieResume(progress)
    val duration = movieRuntimeMillis(resume, enriched?.durationMillis)
    val metadata = listOfNotNull(
        catalogMetadataLabel(releaseDate ?: presentation.movieYear(), display.rating ?: movie.rating).takeIf(String::isNotBlank),
        duration?.let(::movieTimeLabel),
        (display.genre ?: movie.genre)?.takeIf(String::isNotBlank),
        presentation.movieEditionLabel(),
    ).joinToString("   •   ")
    val story = error ?: plot ?: if (isLoading) "Chargement des détails…" else null
    val play = remember { FocusRequester() }
    val restart = remember { FocusRequester() }
    val info = remember { FocusRequester() }
    val editions = remember { FocusRequester() }
    val covers = remember { FocusRequester() }
    var showInfo by rememberSaveable(movie.id) { mutableStateOf(false) }
    var fromBeginning by rememberSaveable(movie.id) { mutableStateOf(false) }
    val returning = related.indexOfFirst { it.id == returningToRelatedId }
    val compact = LocalDensity.current.fontScale > 1.1f || (resume != null && (hasVersions || error != null))
    BackHandler { if (showInfo) { showInfo = false; info.requestFocus() } else onBack() }
    LaunchedEffect(movie.id) {
        when {
            returnToVersions && hasVersions -> editions
            fromBeginning && resume != null -> restart
            returning >= 0 -> covers
            else -> play
        }.requestFocus()
        returnToVersions = false
        fromBeginning = false
    }
    Box(Modifier.fillMaxSize()) {
        DetailSurface(
            CatalogSearchKind.Movies, title, metadata, story, enriched?.backdropUrl, display.posterUrl ?: movie.posterUrl,
            play, covers.takeIf { related.isNotEmpty() },
            actions = { lens ->
                MovieAction(
                    when {
                        resume != null -> "Reprendre"
                        watched -> "Revoir"
                        else -> "Regarder"
                    },
                    Icons.Rounded.PlayArrow, { onPlay(false) },
                    Modifier.focusRequester(play).focusProperties { left = lens }, primary = true,
                    progress = if (duration != null) resume?.copy(durationMillis = duration) else resume,
                    compact = compact,
                )
                if (resume != null) {
                    MovieAction("Depuis le début", Icons.Rounded.Refresh, {
                        fromBeginning = true
                        onPlay(true)
                    }, Modifier.focusRequester(restart), compact = compact)
                }
                MovieAction(
                    if (isFavorite) "Dans ma liste" else "Ma liste",
                    if (isFavorite) Icons.Rounded.Check else Icons.Rounded.Add, onFavoriteToggled,
                    description = if (isFavorite) "Retirer de ma liste" else "Ajouter à ma liste", compact = compact,
                )
                MovieAction("Détails", Icons.Rounded.Info, { showInfo = true }, Modifier.focusRequester(info), compact = compact)
                if (hasVersions) {
                    MovieAction("Versions", Icons.AutoMirrored.Rounded.List, onOpenVersions,
                        Modifier.focusRequester(editions), compact = compact)
                }
                if (error != null) {
                    MovieAction("Réessayer", Icons.Rounded.Refresh, { play.requestFocus(); onRetry() }, compact = compact)
                }
            },
        ) {
            if (related.isNotEmpty()) {
                RelatedMovies(movie, related, returning.coerceAtLeast(0), covers, play, onRelated)
            }
        }
        if (showInfo) {
            MediaSynopsis(title, plot, { showInfo = false; info.requestFocus() },
                enriched?.director, enriched?.cast, metadata)
        }
    }
}

@Composable
private fun RelatedMovies(
    movie: MediaItem,
    related: List<MediaItem>,
    returning: Int,
    covers: FocusRequester,
    play: FocusRequester,
    onRelated: (MediaItem) -> Unit,
) {
    var selected by remember { mutableIntStateOf(-1) }
    val title = remember(movie, related) { relatedMoviesLabel(movie, related.first()) }
    Column {
        DetailRailHeading(title, detailCount(selected, related.size, "film"))
        DetailRail(related.size, returning, covers, play,
            onSelection = { index, focused -> selected = if (focused) index else -1 },
            onOpen = { onRelated(related[it]) },
        ) { index, focused, click ->
            val item = related[index]
            val presentation = remember(item) { mediaTitlePresentation(item.name, item.releaseDate) }
            DetailCover(presentation.movieTitleWithoutYear(),
                listOfNotNull(catalogReleaseYear(item.releaseDate) ?: presentation.movieYear(), item.genre)
                    .joinToString(" · "), item.posterUrl, focused, click)
        }
    }
}
