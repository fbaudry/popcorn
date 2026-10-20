package com.popcorn.live.ui.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.CatalogHeader
import com.popcorn.live.ui.components.CatalogSidebar
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.MediaMetadataLine
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.LibraryItemKind
import kotlinx.coroutines.flow.first

@Composable
fun MediaScreen(
    section: AppSection,
    kind: MediaKind,
    state: MediaUiState,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onMenuItemSelected: (String) -> Unit,
    onSearchChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onItemSelected: (MediaItem) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    onResumeSelected: (PlaybackProgress) -> Unit,
    onBackFromDetails: () -> Unit,
    onEpisodeSelected: (MediaItem, SeriesEpisode) -> Unit,
    onSeasonSelected: (Int) -> Unit = {},
    onWatchedChanged: (String, Boolean) -> Unit = { _, _ -> },
    onRetryDetails: () -> Unit = {},
    movieDetailsState: MovieDetailsUiState = MovieDetailsUiState(),
    onMoviePlay: (MediaItem, Boolean) -> Unit = { _, _ -> },
    onRetryMovieDetails: () -> Unit = {},
) {
    // These states outlive the details branch and are saved while fullscreen playback is open.
    val gridState = rememberLazyGridState()
    val resumeGridState = rememberLazyGridState()
    val sidebarState = rememberLazyListState()
    var returnItemId by rememberSaveable { mutableStateOf<Int?>(null) }
    var returnResumeId by rememberSaveable { mutableStateOf<String?>(null) }
    var restoreCardFocus by rememberSaveable { mutableStateOf(false) }
    val scope = "${state.selectedMenuItemId}\n${state.searchQuery}"
    var previousScope by rememberSaveable { mutableStateOf(scope) }
    LaunchedEffect(scope) {
        if (previousScope != scope) {
            restoreCardFocus = false
            gridState.scrollToItem(0)
            resumeGridState.scrollToItem(0)
            previousScope = scope
        }
    }
    movieDetailsState.movie?.let { movie ->
        MovieDetailsScreen(
            movie = movie,
            isFavorite = movie.id in state.favoriteItemIds,
            progress = state.progressByItemId[movie.id.toString()],
            details = movieDetailsState.details,
            isLoading = movieDetailsState.isLoading,
            error = movieDetailsState.error,
            onPlay = { fromBeginning -> onMoviePlay(movieDetailsState.details?.movie ?: movie, fromBeginning) },
            onFavoriteToggled = { onFavoriteToggled(movie) },
            onRetry = onRetryMovieDetails,
            onBack = {
                returnItemId = movie.id
                returnResumeId = movie.id.toString()
                restoreCardFocus = true
                onBackFromDetails()
            },
        )
        return
    }
    state.selectedSeries?.let { series ->
        SeriesDetailsScreen(
            series = series, state = state, onBack = {
                returnItemId = series.id
                returnResumeId = series.id.toString()
                restoreCardFocus = true
                onBackFromDetails()
            },
            onEpisodeSelected = onEpisodeSelected, onSeasonSelected = onSeasonSelected,
            onWatchedChanged = onWatchedChanged, onFavoriteToggled = onFavoriteToggled,
            onRetry = onRetryDetails,
        )
        return
    }
    val resumeSelected = state.selectedMenuItemId == CatalogMenuIds.RESUME
    val restoreTargetExists = restoreCardFocus && if (resumeSelected) {
        state.resumeItems.any { resumeCardId(it) == returnResumeId }
    } else {
        state.visibleItems.any { it.id == returnItemId }
    }
    LaunchedEffect(restoreCardFocus, restoreTargetExists) {
        if (restoreCardFocus && !restoreTargetExists) restoreCardFocus = false
    }
    val progressByMediaId = remember(state.progressByItemId, kind) {
        state.progressByItemId.values.sortedBy { it.updatedAtMillis }
            .associateBy { if (kind == MediaKind.Series) it.parentId else it.itemId }
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Obsidian, Color(0xFF101827), Obsidian),
                ),
            )
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        CatalogSidebar(
            section = section,
            menuItems = state.menuItems,
            selectedMenuItemId = state.selectedMenuItemId,
            selectedSection = selectedSection,
            onSectionSelected = onSectionSelected,
            onMenuItemSelected = onMenuItemSelected,
            menuListState = sidebarState,
        )
        Spacer(Modifier.width(18.dp))
        Column(Modifier.fillMaxSize()) {
            CatalogHeader(
                title = section.title,
                searchPlaceholder = if (kind == MediaKind.Movies) "Rechercher un film" else "Rechercher une série",
                searchQuery = state.searchQuery,
                searchSuggestions = state.searchSuggestions,
                isApproximateSearch = state.isApproximateSearch,
                searchScope = state.menuItems.firstOrNull { it.id == state.selectedMenuItemId }?.title
                    ?.let { catalogMenuLabel(it).scopeTitle }
                    ?: if (kind == MediaKind.Movies) "Tous les films" else "Toutes les séries",
                resultCount = if (state.selectedMenuItemId == CatalogMenuIds.RESUME) {
                    state.resumeItems.size
                } else {
                    state.visibleItems.size
                },
                isRefreshing = state.isRefreshing,
                refreshError = state.metadata.lastRefreshError,
                hasCachedCatalog = state.categories.isNotEmpty() || state.visibleItems.isNotEmpty(),
                onSearchChanged = onSearchChanged,
                onRefresh = onRefresh,
                requestSearchFocusOnOpen = !restoreCardFocus || !restoreTargetExists,
            )
            Spacer(Modifier.height(14.dp))
            when {
                state.blockingError != null -> BlockingMessage(
                    title = "Catalogue indisponible",
                    message = "Vérifie la connexion, puis réessaie.",
                    actionLabel = "Réessayer",
                    onAction = onRefresh,
                )
                state.metadata.lastSuccessfulRefreshAt == null && state.categories.isEmpty() && state.visibleItems.isEmpty() -> BlockingMessage(
                    title = "Chargement du catalogue",
                    message = "Le catalogue sera disponible dans un instant.",
                    isLoading = true,
                )
                state.selectedMenuItemId == CatalogMenuIds.RESUME && state.resumeItems.isEmpty() -> BlockingMessage(
                    title = "Aucune reprise",
                    message = if (state.searchQuery.isBlank()) {
                        "Les films et épisodes commencés apparaîtront ici."
                    } else {
                        "Aucune reprise ne correspond à ta recherche."
                    },
                )
                state.selectedMenuItemId == CatalogMenuIds.RESUME -> ResumeGrid(
                    items = state.resumeItems,
                    gridState = resumeGridState,
                    restoreItemId = returnResumeId.takeIf { restoreCardFocus },
                    onFocusRestored = { restoreCardFocus = false },
                    onResumeSelected = { item ->
                        returnResumeId = resumeCardId(item)
                        restoreCardFocus = true
                        onResumeSelected(item)
                    },
                )
                state.visibleItems.isEmpty() -> BlockingMessage(
                    title = mediaEmptyTitle(kind, state),
                    message = mediaEmptyMessage(kind, state),
                    actionLabel = if (state.searchQuery.isNotBlank() && state.selectedMenuItemId == CatalogMenuIds.ALL) {
                        "Effacer la recherche"
                    } else if (kind == MediaKind.Movies) "Tous les films" else "Toutes les séries",
                    onAction = {
                        if (state.searchQuery.isNotBlank() && state.selectedMenuItemId == CatalogMenuIds.ALL) onSearchChanged("")
                        else onMenuItemSelected(CatalogMenuIds.ALL)
                    },
                )
                else -> MediaGrid(
                    items = state.visibleItems,
                    favoriteItemIds = state.favoriteItemIds,
                    progressByMediaId = progressByMediaId,
                    gridState = gridState,
                    restoreItemId = returnItemId.takeIf { restoreCardFocus },
                    onFocusRestored = { restoreCardFocus = false },
                    onItemSelected = { item ->
                        returnItemId = item.id
                        restoreCardFocus = true
                        onItemSelected(item)
                    },
                    onFavoriteToggled = onFavoriteToggled,
                )
            }
        }
    }
}

@Composable
private fun MediaGrid(
    items: List<MediaItem>,
    favoriteItemIds: Set<Int>,
    progressByMediaId: Map<String?, PlaybackProgress>,
    gridState: LazyGridState,
    restoreItemId: Int?,
    onFocusRestored: () -> Unit,
    onItemSelected: (MediaItem) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
) {
    val restoreRequester = remember { FocusRequester() }
    RestoreGridFocus(gridState, if (restoreItemId == null) -1 else items.indexOfFirst { it.id == restoreItemId }, restoreRequester, onFocusRestored)
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, key = { _, item -> "${item.kind.storageKey}-${item.id}" }) { _, item ->
            MediaCard(
                item = item,
                isFavorite = item.id in favoriteItemIds,
                progress = progressByMediaId[item.id.toString()],
                modifier = if (item.id == restoreItemId) Modifier.focusRequester(restoreRequester) else Modifier,
                onItemSelected = onItemSelected,
                onFavoriteToggled = onFavoriteToggled,
            )
        }
    }
}

@Composable
private fun RestoreGridFocus(
    gridState: LazyGridState,
    targetIndex: Int,
    focusRequester: FocusRequester,
    onRestored: () -> Unit,
) {
    // Run on grid entry only. Running when the click updates its target would consume restoration
    // before the series-details request has had time to replace the catalog.
    LaunchedEffect(Unit) {
        if (targetIndex >= 0) {
            snapshotFlow { gridState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            if (gridState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
                gridState.scrollToItem(targetIndex)
                snapshotFlow { gridState.layoutInfo.visibleItemsInfo }.first { visible -> visible.any { it.index == targetIndex } }
            }
            repeat(4) {
                withFrameNanos { }
                if (runCatching { focusRequester.requestFocus() }.getOrDefault(false)) {
                    onRestored()
                    return@LaunchedEffect
                }
            }
        }
    }
}

@Composable
private fun MediaCard(
    item: MediaItem,
    isFavorite: Boolean,
    progress: PlaybackProgress?,
    onItemSelected: (MediaItem) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val presentation = remember(item.name, item.releaseDate) { mediaTitlePresentation(item.name, item.releaseDate) }
    val shape = RoundedCornerShape(14.dp)
    val background = if (focused) {
        Brush.linearGradient(listOf(SurfaceHighest, Color(0xFF173A52)))
    } else {
        Brush.linearGradient(listOf(SurfaceHigh, Color(0xFF17202D)))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.hasFocus }
            .clip(shape)
            .background(background)
            .border(
                BorderStroke(2.dp, if (focused) ElectricCyan else Color.Transparent),
                shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onItemSelected(item) },
            )
            .focusable(interactionSource = interactionSource),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            ChannelLogo(
                name = presentation.title,
                imageUrl = item.posterUrl,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 0.dp,
                contentPadding = 0.dp,
                framed = false,
                fallbackStyle = MaterialTheme.typography.displayLarge,
                contentScale = ContentScale.Crop,
            )
            FavoriteButton(
                isFavorite = isFavorite,
                onClick = { onFavoriteToggled(item) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            )
            if (progress != null) {
                Text(
                    text = "Reprendre",
                    color = TextPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        ProgressLine(progress)
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
                .background(Color.Black.copy(alpha = 0.34f))
                .padding(horizontal = 9.dp, vertical = 7.dp),
        ) {
            Text(
                text = presentation.title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val metadata = remember(item.releaseDate, item.rating) {
                catalogMetadataLabel(item.releaseDate, item.rating)
            }
            if (metadata.isNotEmpty() || presentation.versionLabels.isNotEmpty()) {
                MediaMetadataLine(metadata, presentation.versionLabels, compact = true)
            }
        }
    }
}

@Composable
private fun ResumeGrid(
    items: List<PlaybackProgress>,
    gridState: LazyGridState,
    restoreItemId: String?,
    onFocusRestored: () -> Unit,
    onResumeSelected: (PlaybackProgress) -> Unit,
) {
    val restoreRequester = remember { FocusRequester() }
    RestoreGridFocus(gridState, if (restoreItemId == null) -1 else items.indexOfFirst { resumeCardId(it) == restoreItemId }, restoreRequester, onFocusRestored)
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, key = { _, item -> "${item.kind.storageKey}-${resumeCardId(item)}" }) { _, item ->
            ResumeCard(
                item = item,
                onResumeSelected = onResumeSelected,
                modifier = if (resumeCardId(item) == restoreItemId) Modifier.focusRequester(restoreRequester) else Modifier,
            )
        }
    }
}
@Composable
private fun ResumeCard(
    item: PlaybackProgress,
    onResumeSelected: (PlaybackProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val background = if (focused) {
        Brush.linearGradient(listOf(SurfaceHighest, Color(0xFF173A52)))
    } else {
        Brush.linearGradient(listOf(SurfaceHigh, Color(0xFF17202D)))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(
                BorderStroke(2.dp, if (focused) ElectricCyan else Color.Transparent),
                shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onResumeSelected(item) },
            )
            .focusable(interactionSource = interactionSource),
    ) {
        ChannelLogo(
            name = catalogDisplayTitle(item.title),
            imageUrl = item.imageUrl,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
            cornerRadius = 0.dp,
            contentPadding = 0.dp,
            framed = false,
            fallbackStyle = MaterialTheme.typography.displayLarge,
            contentScale = ContentScale.Crop,
        )
        ProgressLine(item)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .background(Color.Black.copy(alpha = 0.34f))
                .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
            Text(
                text = catalogDisplayTitle(item.title),
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = progressText(item),
                color = ElectricCyan,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ProgressLine(progress: PlaybackProgress?) {
    Box(Modifier.fillMaxWidth().height(3.dp).background(SurfaceHigh)) {
        if (progress != null && progress.durationMillis > 0) {
            val fraction = (progress.positionMillis.toFloat() / progress.durationMillis).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(ElectricCyan))
        }
    }
}

@Composable
private fun FavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    val backgroundColor = when {
        focused -> ElectricCyan
        isFavorite -> ElectricCyan.copy(alpha = 0.24f)
        else -> Color.Black.copy(alpha = 0.42f)
    }
    val contentColor = if (focused) Color.Black else ElectricCyan

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(34.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(BorderStroke(if (focused) 2.dp else 1.dp, ElectricCyan.copy(alpha = 0.52f)), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource)
            .semantics {
                contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris"
            },
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = if (isFavorite || focused) contentColor else TextSecondary,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun BlockingMessage(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    isLoading: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceLow.copy(alpha = 0.74f))
            .padding(24.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isLoading) {
                CircularProgressIndicator(color = ElectricCyan, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(16.dp))
            }
            Text(
                text = title,
                color = TextPrimary,
                style = MaterialTheme.typography.headlineLarge,
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                color = TextSecondary,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (actionLabel != null) {
                Spacer(Modifier.height(18.dp))
                TvActionButton(label = actionLabel, onClick = onAction)
            }
        }
    }
}

private fun mediaEmptyTitle(kind: MediaKind, state: MediaUiState): String = when {
    state.searchQuery.isNotBlank() -> "Aucun résultat"
    state.selectedMenuItemId == CatalogMenuIds.FAVORITES -> "Aucun favori"
    kind == MediaKind.Movies -> "Aucun film"
    else -> "Aucune série"
}

private fun mediaEmptyMessage(kind: MediaKind, state: MediaUiState): String = when {
    state.searchQuery.isNotBlank() && state.selectedMenuItemId != CatalogMenuIds.ALL -> {
        val catalogTitle = if (kind == MediaKind.Movies) "Tous les films" else "Toutes les séries"
        "Aucun résultat dans cette sélection. Choisis « $catalogTitle » pour élargir la recherche."
    }
    state.searchQuery.isNotBlank() -> "Aucun résultat dans le catalogue. Essaie d'autres mots."
    state.selectedMenuItemId == CatalogMenuIds.FAVORITES -> {
        val label = if (kind == MediaKind.Movies) "films" else "séries"
        "Ajoute des $label avec l'étoile pour les retrouver ici."
    }
    else -> "Actualise le catalogue ou choisis une autre catégorie."
}

private fun progressText(item: PlaybackProgress): String {
    return if (item.durationMillis > item.positionMillis) {
        "Il reste ${playbackTimeLabel(item.durationMillis - item.positionMillis)}"
    } else {
        "Reprendre à ${playbackTimeLabel(item.positionMillis)}"
    }
}

private fun resumeCardId(item: PlaybackProgress): String =
    if (item.kind == LibraryItemKind.Series) item.parentId ?: item.itemId else item.itemId
