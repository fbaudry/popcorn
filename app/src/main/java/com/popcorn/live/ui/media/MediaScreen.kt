package com.popcorn.live.ui.media

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.CatalogBody
import com.popcorn.live.ui.components.CatalogHeader
import com.popcorn.live.ui.components.CatalogSidebar
import com.popcorn.live.ui.components.CatalogTopBar
import com.popcorn.live.ui.components.RestoreGridFocus
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.MediaMetadataLine
import com.popcorn.live.ui.components.exitLeftToCatalogSidebar
import com.popcorn.live.ui.components.requestSelectedCatalogItemFocus
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.LibraryItemKind

private val mediaGridRowSpacing = 16.dp
private val mediaCardDetailsHeight = 70.dp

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
    onEpisodeSelected: (MediaItem, SeriesEpisode) -> Unit,
    onSeasonSelected: (Int) -> Unit = {},
    onWatchedChanged: (String, Boolean) -> Unit = { _, _ -> },
    onRetryDetails: () -> Unit = {},
    movieDetailsState: MovieDetailsUiState = MovieDetailsUiState(),
    onMoviePlay: (MediaItem, Boolean) -> Unit = { _, _ -> },
    onRetryMovieDetails: () -> Unit = {},
    bodyModifier: Modifier = Modifier,
) {
    // These states outlive the details branch and are saved while fullscreen playback is open.
    val gridState = rememberLazyGridState()
    val resumeGridState = rememberLazyGridState()
    val sidebarState = rememberLazyListState()
    val seriesDetailStates = rememberSaveableStateHolder()
    val selectedMenuFocus = remember { FocusRequester() }
    val shelfFocus = remember { FocusRequester() }
    val focusScope = rememberCoroutineScope()
    var placedEntryFocus by remember { mutableStateOf(false) }
    var browsedThisEntry by remember { mutableStateOf(false) }
    var showLanguagePicker by rememberSaveable { mutableStateOf(false) }
    val onExitLeft = {
        focusScope.requestSelectedCatalogItemFocus(
            state.menuItems, state.selectedMenuItemId, sidebarState, selectedMenuFocus,
        )
    }
    var returnItemId by rememberSaveable { mutableStateOf<Int?>(null) }
    var returnResumeId by rememberSaveable { mutableStateOf<String?>(null) }
    var returnResumeFromShelf by rememberSaveable { mutableStateOf(false) }
    var restoreCardFocus by rememberSaveable { mutableStateOf(false) }
    val scope = "${state.selectedMenuItemId}\n${state.selectedLanguage.orEmpty()}\n${state.searchQuery}"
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
        seriesDetailStates.SaveableStateProvider(series.id) {
            SeriesDetailsScreen(
                series = series, state = state, onBack = {
                    seriesDetailStates.removeState(series.id)
                    returnItemId = series.id
                    returnResumeId = series.id.toString()
                    restoreCardFocus = true
                    onBackFromDetails()
                },
                onEpisodeSelected = onEpisodeSelected, onSeasonSelected = onSeasonSelected,
                onWatchedChanged = onWatchedChanged, onFavoriteToggled = onFavoriteToggled,
                onRetry = onRetryDetails,
            )
        }
        return
    }
    val resumeSelected = state.selectedMenuItemId == CatalogMenuIds.RESUME
    val narrowed = state.selectedMenuItemId != CatalogMenuIds.ALL || state.selectedLanguage != null
    val browsingAll = !narrowed && state.searchQuery.isBlank()
    val isCatalogLoading = !resumeSelected && state.visibleItems.isEmpty() && (
        state.isMoviePreview ||
            (state.metadata.lastSuccessfulRefreshAt == null && state.categories.isEmpty())
        )
    val shelfItems = if (browsingAll) state.resumeItems.take(3) else emptyList()
    var focusedItemId by remember(scope) { mutableStateOf<Int?>(null) }
    val focusedItem = remember(focusedItemId, state.visibleItems) {
        state.visibleItems.firstOrNull { it.id == focusedItemId } ?: state.visibleItems.firstOrNull()
    }
    val shelfReturnId = returnResumeId?.takeIf { id ->
        restoreCardFocus && returnResumeFromShelf && shelfItems.any { resumeCardId(it) == id }
    }
    val firstShelfId = shelfItems.firstOrNull()?.let(::resumeCardId)
    val shelfTarget = shelfReturnId ?: firstShelfId?.takeIf {
        !restoreCardFocus && !placedEntryFocus && !browsedThisEntry
    }
    val restoreTargetExists = restoreCardFocus && (
        shelfReturnId != null || if (resumeSelected) {
            state.resumeItems.any { resumeCardId(it) == returnResumeId }
        } else {
            state.visibleItems.any { it.id == returnItemId }
        }
    )
    LaunchedEffect(restoreCardFocus, restoreTargetExists) {
        if (restoreCardFocus && !restoreTargetExists) restoreCardFocus = false
    }
    LaunchedEffect(shelfTarget) {
        if (shelfTarget != null) {
            withFrameNanos { }
            if (shelfFocus.requestFocus()) {
                placedEntryFocus = true
                if (shelfReturnId != null) restoreCardFocus = false
            }
        }
    }
    val shelfOrGridResume: (PlaybackProgress, Boolean) -> Unit = { item, fromShelf ->
        val id = resumeCardId(item)
        returnItemId = id.toIntOrNull()
        returnResumeId = id
        returnResumeFromShelf = fromShelf
        restoreCardFocus = true
        onResumeSelected(item)
    }
    val menuTitle = state.menuItems.firstOrNull { it.id == state.selectedMenuItemId }?.title
        ?.let { catalogMenuLabel(it).scopeTitle }
        ?: if (kind == MediaKind.Movies) "Tous les films" else "Toutes les séries"
    val searchScope = state.selectedLanguage?.let { "$menuTitle · ${mediaLanguageLabel(it)}" } ?: menuTitle
    val progressByMediaId = remember(state.progressByItemId, kind) {
        state.progressByItemId.values.sortedBy { it.updatedAtMillis }
            .associateBy { if (kind == MediaKind.Series) it.parentId else it.itemId }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) browsedThisEntry = true
                false
            }
            .background(CatalogBackground)
            .padding(horizontal = 28.dp, vertical = 14.dp),
    ) {
        CatalogTopBar(selectedSection, onSectionSelected, onOpenSettings)
        Spacer(Modifier.height(12.dp))
        CatalogBody(
            modifier = Modifier.weight(1f).then(bodyModifier),
            sidebar = {
                CatalogSidebar(
                    section = section,
                    menuItems = state.menuItems,
                    selectedMenuItemId = state.selectedMenuItemId,
                    onMenuItemSelected = onMenuItemSelected,
                    menuListState = sidebarState,
                    selectedItemFocusRequester = selectedMenuFocus,
                )
            },
        ) {
            Column(Modifier.fillMaxSize()) {
                CatalogHeader(
                    title = section.title,
                    searchPlaceholder = if (kind == MediaKind.Movies) "Rechercher un film" else "Rechercher une série",
                    searchQuery = state.searchQuery,
                    searchSuggestions = state.searchSuggestions,
                    isApproximateSearch = state.isApproximateSearch,
                    searchScope = searchScope,
                    resultCount = when {
                        resumeSelected -> state.resumeItems.size
                        state.isMoviePreview || isCatalogLoading -> null
                        else -> state.visibleItems.size
                    },
                    isRefreshing = state.isRefreshing,
                    refreshError = state.metadata.lastRefreshError,
                    catalogReadFailed = state.catalogReadFailed && state.visibleItems.isNotEmpty(),
                    hasCachedCatalog = state.categories.isNotEmpty() || state.visibleItems.isNotEmpty() ||
                        state.metadata.lastSuccessfulRefreshAt != null,
                    onSearchChanged = onSearchChanged,
                    onRefresh = onRefresh,
                    requestSearchFocusOnOpen = !restoreTargetExists && shelfTarget == null,
                    onSearchEverywhere = onSearchEverywhere.takeIf { narrowed },
                    actions = {
                        if (state.languageChoices.isNotEmpty()) {
                            TvActionButton(
                                label = state.selectedLanguage?.let { "Langue · ${mediaLanguageLabel(it)}" } ?: "Langue",
                                onClick = { showLanguagePicker = true },
                            )
                        }
                    },
                )
                Spacer(Modifier.height(14.dp))
                if (shelfItems.isNotEmpty()) {
                    Column {
                        Text("Reprendre", color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().exitLeftToCatalogSidebar(onExitLeft),
                        ) {
                            shelfItems.forEach { item ->
                                val id = resumeCardId(item)
                                key(id) {
                                    val focusModifier = if (id == shelfTarget) Modifier.focusRequester(shelfFocus) else Modifier
                                    ResumeCard(
                                        item = item,
                                        onResumeSelected = { shelfOrGridResume(it, true) },
                                        modifier = focusModifier.weight(1f),
                                        compact = true,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
                when {
                    state.blockingError != null && !resumeSelected -> BlockingMessage(
                        title = "Catalogue indisponible",
                        message = if (state.catalogReadFailed) {
                            "Le catalogue enregistré n’a pas pu être lu. Réessaie."
                        } else {
                            "Vérifie la connexion, puis réessaie."
                        },
                        actionLabel = "Réessayer",
                        onAction = onRefresh,
                    )
                    kind == MediaKind.Series && isCatalogLoading -> BlockingMessage(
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
                        onResumeSelected = { shelfOrGridResume(it, false) },
                        onExitLeft = onExitLeft,
                    )
                    state.visibleItems.isEmpty() && !isCatalogLoading -> BlockingMessage(
                        title = mediaEmptyTitle(kind, state),
                        message = mediaEmptyMessage(kind, state),
                        actionLabel = when {
                            state.searchQuery.isNotBlank() && narrowed -> "Chercher partout"
                            state.searchQuery.isNotBlank() -> "Effacer la recherche"
                            narrowed -> if (kind == MediaKind.Movies) "Tous les films" else "Toutes les séries"
                            else -> null
                        },
                        onAction = {
                            if (narrowed) onSearchEverywhere() else onSearchChanged("")
                        },
                    )
                    else -> Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        MediaGrid(
                            items = state.visibleItems,
                            catalogRevision = state.metadata.lastSuccessfulRefreshAt,
                            showSkeleton = isCatalogLoading,
                            favoriteItemIds = state.favoriteItemIds,
                            progressByMediaId = progressByMediaId,
                            gridState = gridState,
                            restoreItemId = returnItemId.takeIf { restoreCardFocus && shelfReturnId == null },
                            onFocusRestored = { restoreCardFocus = false },
                            onItemSelected = { item ->
                                returnItemId = item.id
                                returnResumeFromShelf = false
                                restoreCardFocus = true
                                onItemSelected(item)
                            },
                            onFocusedItem = { focusedItemId = it.id },
                            onFavoriteToggled = onFavoriteToggled,
                            onExitLeft = onExitLeft,
                            modifier = Modifier.weight(2.2f),
                        )
                        MediaFocusPanel(
                            item = focusedItem,
                            catalogRevision = state.metadata.lastSuccessfulRefreshAt,
                            loadFocusDetails = loadFocusDetails,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
    if (showLanguagePicker && state.languageChoices.isNotEmpty()) {
        MediaLanguagePicker(
            choices = state.languageChoices,
            selected = state.selectedLanguage,
            onSelect = {
                onLanguageSelected(it)
                showLanguagePicker = false
            },
            onBack = { showLanguagePicker = false },
        )
    }
}

@Composable
private fun MediaLanguagePicker(
    choices: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val languageOptions = remember(choices) { listOf(null) + choices }
    val firstIndex = languageOptions.indexOf(selected).coerceAtLeast(0)
    Dialog(onDismissRequest = onBack) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.width(360.dp).clip(RoundedCornerShape(20.dp))
                .background(SurfaceLow).padding(16.dp),
        ) {
            Text("Langue", color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
            LazyColumn(
                state = rememberLazyListState(initialFirstVisibleItemIndex = firstIndex),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.heightIn(max = 272.dp),
            ) {
                items(languageOptions, key = { it ?: "all" }) { language ->
                    val isSelected = language == selected
                    TvActionButton(
                        label = language?.let(::mediaLanguageLabel) ?: "Toutes les langues",
                        onClick = { onSelect(language) },
                        modifier = (if (isSelected) Modifier.focusRequester(focus) else Modifier).fillMaxWidth(),
                        selected = isSelected,
                    )
                }
            }
            TvActionButton("Retour", onBack, Modifier.fillMaxWidth())
        }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            focus.requestFocus()
        }
    }
}

@Composable
private fun MediaGrid(
    items: List<MediaItem>,
    catalogRevision: Long?,
    showSkeleton: Boolean,
    favoriteItemIds: Set<Int>,
    progressByMediaId: Map<String?, PlaybackProgress>,
    gridState: LazyGridState,
    restoreItemId: Int?,
    onFocusRestored: () -> Unit,
    onItemSelected: (MediaItem) -> Unit,
    onFocusedItem: (MediaItem) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    onExitLeft: () -> Boolean,
    modifier: Modifier,
) {
    val restoreRequester = remember { FocusRequester() }
    val cardIndex = items.indexOfFirst { it.id == restoreItemId }
    RestoreGridFocus(gridState, cardIndex, restoreRequester, onFocusRestored)
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 122.dp),
        verticalArrangement = Arrangement.spacedBy(mediaGridRowSpacing),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        modifier = modifier
            .fillMaxHeight()
            .mediaGridNavigation(gridState)
            .exitLeftToCatalogSidebar(onExitLeft)
            .semantics { if (showSkeleton) contentDescription = "Chargement des films" },
    ) {
        if (showSkeleton) {
            items(24, key = { "movie-placeholder-$it" }) {
                MovieCardSkeleton()
            }
        }
        itemsIndexed(items, key = { _, item -> "${item.kind.storageKey}-${item.id}" }) { index, item ->
            MediaCard(
                item = item,
                catalogRevision = catalogRevision,
                isFavorite = item.id in favoriteItemIds,
                progress = progressByMediaId[item.id.toString()],
                modifier = Modifier.mediaGridCell(index)
                    .then(if (item.id == restoreItemId) Modifier.focusRequester(restoreRequester) else Modifier),
                onItemSelected = onItemSelected,
                onFocusGained = { onFocusedItem(item) },
                onFavoriteToggled = onFavoriteToggled,
            )
        }
    }
}

@Composable
private fun MovieCardSkeleton() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceLow)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(SurfaceHigh))
        ProgressLine(null)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().height(mediaCardDetailsHeight).padding(horizontal = 9.dp, vertical = 10.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.8f).height(14.dp).background(SurfaceHigh, RoundedCornerShape(4.dp)))
            Box(Modifier.fillMaxWidth(0.4f).height(10.dp).background(SurfaceHigh, RoundedCornerShape(4.dp)))
        }
    }
}

@Composable
private fun MediaCard(
    item: MediaItem,
    catalogRevision: Long?,
    isFavorite: Boolean,
    progress: PlaybackProgress?,
    onItemSelected: (MediaItem) -> Unit,
    onFocusGained: () -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val loaded = rememberLoadedMediaCard(item.kind, item.id, catalogRevision).item ?: item
    val presentation = remember(loaded.name, loaded.releaseDate) { mediaTitlePresentation(loaded.name, loaded.releaseDate) }
    val shape = RoundedCornerShape(14.dp)
    val background = if (focused) SurfaceHigh else SurfaceLow
    val artworkScale by animateFloatAsState(
        targetValue = if (focused) PopcornMotion.ARTWORK_FOCUS_SCALE else 1f,
        animationSpec = tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing),
        label = "media-artwork-focus",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                if (it.hasFocus && !focused) onFocusGained()
                focused = it.hasFocus
            }
            .clip(shape)
            .background(background)
            .border(
                BorderStroke(2.5.dp, if (focused) FocusSurface else Color.Transparent),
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
                .aspectRatio(2f / 3f)
                .clipToBounds(),
        ) {
            ChannelLogo(
                name = presentation.title,
                imageUrl = loaded.posterUrl ?: item.posterUrl,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = artworkScale
                    scaleY = artworkScale
                },
                cornerRadius = 0.dp,
                contentPadding = 0.dp,
                framed = false,
                fallbackStyle = MaterialTheme.typography.displayLarge,
                contentScale = ContentScale.Crop,
            )
            if (focused) {
                FavoriteButton(
                    isFavorite = isFavorite,
                    onClick = { onFavoriteToggled(item) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
            } else if (isFavorite) {
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = "Favori",
                    tint = Accent,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp),
                )
            }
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
                .height(mediaCardDetailsHeight)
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
            val metadata = remember(loaded.releaseDate, loaded.rating) {
                catalogMetadataLabel(loaded.releaseDate, loaded.rating)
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
    onExitLeft: () -> Boolean,
) {
    val restoreRequester = remember { FocusRequester() }
    RestoreGridFocus(gridState, if (restoreItemId == null) -1 else items.indexOfFirst { resumeCardId(it) == restoreItemId }, restoreRequester, onFocusRestored)
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        modifier = Modifier.fillMaxSize().exitLeftToCatalogSidebar(onExitLeft),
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
    compact: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val background = if (focused) SurfaceHigh else SurfaceLow

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(
                BorderStroke(2.5.dp, if (focused) FocusSurface else Color.Transparent),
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
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(76.dp)) {
                ChannelLogo(
                    name = catalogDisplayTitle(item.title),
                    imageUrl = item.imageUrl,
                    modifier = Modifier.width(51.dp).fillMaxHeight(),
                    cornerRadius = 0.dp,
                    contentPadding = 0.dp,
                    framed = false,
                    contentScale = ContentScale.Crop,
                )
                ResumeCardDetails(item, Modifier.weight(1f).fillMaxHeight())
            }
            ProgressLine(item)
        } else {
            ChannelLogo(
                name = catalogDisplayTitle(item.title),
                imageUrl = item.imageUrl,
                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                cornerRadius = 0.dp,
                contentPadding = 0.dp,
                framed = false,
                fallbackStyle = MaterialTheme.typography.displayLarge,
                contentScale = ContentScale.Crop,
            )
            ProgressLine(item)
            ResumeCardDetails(item, Modifier.fillMaxWidth().height(76.dp))
        }
    }
}

@Composable
private fun ResumeCardDetails(item: PlaybackProgress, modifier: Modifier) {
    Column(modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(
            text = catalogDisplayTitle(item.title),
            color = TextPrimary,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = progressText(item),
            color = TextSecondary,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProgressLine(progress: PlaybackProgress?) {
    Box(Modifier.fillMaxWidth().height(3.dp).background(SurfaceHigh)) {
        if (progress != null && progress.durationMillis > 0) {
            val fraction = (progress.positionMillis.toFloat() / progress.durationMillis).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(Accent))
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
    val shape = RoundedCornerShape(9.dp)
    val backgroundColor = when {
        focused -> SurfaceHighest
        isFavorite -> SurfaceHigh
        else -> Color.Black.copy(alpha = 0.52f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(34.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource)
            .semantics {
                contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris"
            }
            .padding(2.dp)
            .background(backgroundColor, shape)
            .border(1.5.dp, if (focused) FocusSurface else Color.Transparent, shape),
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = if (isFavorite) Accent else if (focused) TextPrimary else TextSecondary,
            modifier = Modifier.size(19.dp),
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
                CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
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
