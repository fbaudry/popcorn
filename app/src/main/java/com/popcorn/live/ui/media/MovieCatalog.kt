package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.CatalogSearchShortcutHint
import com.popcorn.live.ui.components.CatalogTopBar
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.flow.first

private const val Columns = 5

private val PlaybackProgress.resumeKey: String get() = parentId ?: itemId

@Composable
internal fun MediaCatalog(
    kind: MediaKind,
    state: MediaUiState,
    resumeArea: Boolean,
    onResumeAreaChanged: (Boolean) -> Unit,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onMenuItemSelected: (String) -> Unit,
    onLanguageSelected: (String?) -> Unit,
    onSearchEverywhere: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onItemSelected: (MediaItem, Rect?) -> Unit,
    onListItemSelected: (MediaItem, Rect?) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    onResumeSelected: (PlaybackProgress) -> Unit,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
    covered: Boolean = false,
    onPrepareBrowseOptions: () -> Unit = {},
    onFinishBrowseOptions: () -> Unit = {},
    onBrowseOptionsChanged: (MediaBrowseOptions) -> Unit = {},
    browseOptionsAvailable: Boolean = false,
) {
    val page = LocalCatalogPage.current
    val series = kind == MediaKind.Series
    val listOnly = state.selectedMenuItemId == CatalogMenuIds.FAVORITES
    val menu = remember(state.menuItems) { state.menuItems.filterNot { it.id == CatalogMenuIds.RESUME } }
    val category = menu.firstOrNull { it.id == state.selectedMenuItemId }
    val heading = category?.let { catalogMenuLabel(it.title).scopeTitle }
        ?: if (series) "Toutes les séries" else "Tous les films"
    val posters = state.moviePosters
    val navigation = state.movieNavigation
    val start = navigation?.start ?: 0
    val end = start + posters.size
    val timeLimited = state.browseOptions.maximumMinutes != null
    val now = if (timeLimited) rememberProgrammeClock() else 0L
    val resumes = state.resumeItems
    val onResume = resumeArea && resumes.isNotEmpty()
    val loading = !state.catalogReadFailed && state.blockingError == null &&
        (state.isCatalogPreview || (posters.isEmpty() && state.categories.isEmpty() && state.metadata.lastSuccessfulRefreshAt == null))
    val progressByPoster = remember(series, resumes, state.progressByItemId) {
        if (series) resumes.associateBy { it.parentId } else state.progressByItemId
    }
    val tab = remember { FocusRequester() }
    val filters = remember { FocusRequester() }
    val resumeFocus = remember { FocusRequester() }
    val posterFocus = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    val rail = rememberLazyListState()
    val search = LocalCatalogSearch.current
    var showFilters by remember { mutableStateOf(false) }
    var menuFocused by remember { mutableStateOf(false) }
    var enterMenu by remember { mutableStateOf(false) }
    var returnToFilters by remember { mutableStateOf(false) }
    var entering by remember(covered) { mutableStateOf(!covered && search?.restoreFocus != true) }
    var gridFocused by remember { mutableStateOf(false) }
    var railFocused by remember { mutableStateOf(false) }
    var pending by remember(covered, state.movieRevision) { mutableStateOf<Int?>(null) }
    var posterId by rememberSaveable { mutableStateOf<Int?>(null) }
    var posterIndex by rememberSaveable { mutableIntStateOf(0) }
    var resumeId by rememberSaveable { mutableStateOf<String?>(null) }
    val resumeIndex = resumes.indexOfFirst { it.resumeKey == resumeId }.coerceAtLeast(0)
    val poster = when {
        posters.isEmpty() -> -1
        posterId == null -> start
        posters.getOrNull(posterIndex - start)?.id == posterId -> posterIndex
        else -> {
            val group = if (listOnly) null else state.movieVersions[posterId]
            val local = posters.indexOfFirst { it.id == posterId || (group != null && it in group) }
            if (local >= 0) start + local else posterIndex.coerceIn(start, end - 1)
        }
    }
    val selection = when {
        onResume -> resumeFocus
        poster >= 0 -> posterFocus
        else -> filters
    }
    fun showResume() {
        pending = null
        onResumeAreaChanged(true)
        entering = true
    }
    fun choose(id: String) {
        if (id == CatalogMenuIds.RESUME) {
            showResume()
            return
        }
        onResumeAreaChanged(false)
        if (id == state.selectedMenuItemId) entering = true else onMenuItemSelected(id)
    }
    BackHandler(!covered && !showFilters && (menuFocused || (!onResume && resumes.isNotEmpty()))) {
        if (menuFocused) entering = true else showResume()
    }
    LaunchedEffect(returnToFilters) {
        if (returnToFilters) {
            withFrameNanos { }
            filters.requestFocus()
            returnToFilters = false
        }
    }
    // A requested row may not be composed yet. Only actual focus changes the preview or OK.
    val target = pending ?: poster
    LaunchedEffect(navigation) {
        if (navigation?.failed == true) pending = null
    }
    LaunchedEffect(entering, loading, selection, pending, poster, resumeIndex, navigation) {
        if ((!entering && pending == null) || loading || covered || showFilters) return@LaunchedEffect
        if (onResume) {
            snapshotFlow { rail.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            if (rail.layoutInfo.visibleItemsInfo.none { it.index == resumeIndex }) rail.scrollToItem(resumeIndex)
        } else if (target >= 0 && posters.isNotEmpty()) {
            if (target !in start until end) {
                // A burst can reach a page edge before the highlighted poster gets there.
                when {
                    target >= end && navigation?.next == true -> navigation.select(posters.lastIndex, 1)
                    target < start && navigation?.previous == true -> navigation.select(0, -1)
                    else -> pending = target.coerceIn(start, end - 1)
                }
                return@LaunchedEffect
            }
            snapshotFlow { grid.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            if (grid.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                grid.scrollToItem((target - Columns).coerceAtLeast(0))
            }
            snapshotFlow { grid.layoutInfo.visibleItemsInfo }.first { items -> items.any { it.index == target } }
        }
        withFrameNanos { }
        if (!entering && pending != target) return@LaunchedEffect
        if (!selection.requestFocus()) filters.requestFocus()
        pending = null
        entering = false
    }
    var removing by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(removing, state.favoriteItemIds) {
        if (removing != null && removing !in state.favoriteItemIds) {
            removing = null
            entering = true
        }
    }
    val status = when {
        navigation?.failed == true -> "Page indisponible · Réessaie avec la flèche"
        state.catalogReadFailed || state.metadata.lastRefreshError != null -> "Actualisation indisponible"
        state.isRefreshing -> "Actualisation…"
        state.isApproximateSearch -> "Résultats proches"
        else -> null
    }
    val showRail = onResume || (resumes.isNotEmpty() && end <= Columns && navigation?.next != true)
    val revision = state.movieRevision ?: state.metadata.lastSuccessfulRefreshAt
    val selectedResume = if (onResume) resumes[resumeIndex] else null
    val localIndex = poster - start
    val selected = if (onResume) null else posters.getOrNull(localIndex)
    val id = when {
        selectedResume == null -> selected?.id
        series -> selectedResume.parentId?.toIntOrNull()
        else -> selectedResume.itemId.toIntOrNull()
    }
    val focused = rememberLoadedMediaCard(kind, id, revision).item ?: selected
    val preview = if (focused != null && !covered) key(kind, revision) {
        val browsing = gridFocused && !showFilters && !onResume
        rememberMoviePreview(
            focused,
            next = if (browsing) posters.getOrNull(localIndex + 1) else null,
            previous = if (browsing) posters.getOrNull(localIndex - 1) else null,
            loadFocusDetails = loadFocusDetails,
        )
    } else null
    Box(Modifier.fillMaxSize().catalogSearchShortcut(enabled = !covered).onPreviewKeyEvent {
        if (it.type == KeyEventType.KeyDown) {
            entering = false
            if (it.key != Key.DirectionUp && it.key != Key.DirectionDown) pending = null
        }
        false
    }) {
        Box(Modifier.matchParentSize().then(page.backdrop).background(Obsidian)) {
            MovieCatalogPanorama(preview?.panorama)
            Box(Modifier.matchParentSize().background(
                Brush.verticalGradient(.21f to Color.Transparent, .47f to Obsidian.copy(alpha = .94f), 1f to Obsidian),
            ))
        }
        val background = when {
            covered -> Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { }
            showFilters -> Modifier.clearAndSetSemantics { }
            else -> Modifier
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 56.dp).padding(top = 32.dp).then(background)) {
            CatalogTopBar(selectedSection, onSectionSelected, onOpenSettings, selectedSectionFocus = tab, downFocus = selection)
            Spacer(Modifier.height(20.dp))
            if (selectedResume != null || selected != null) {
                MediaFocusPanel(
                    focused, preview?.details, selectedResume,
                    versions = !listOnly && selected != null && selected.id in state.movieVersions,
                    compact = showRail, showAction = railFocused || gridFocused,
                    modifier = page.controls.then(page.title),
                )
            }
            Row(Modifier.weight(1f).fillMaxWidth().then(page.controls)) {
                MediaCategories(
                    menu, state.selectedMenuItemId, tab, enterMenu, { enterMenu = false }, ::choose,
                    Modifier.fillMaxWidth(.19f).onFocusChanged { menuFocused = it.hasFocus }.focusGroup(),
                )
                Spacer(Modifier.padding(horizontal = 25.dp, vertical = 7.dp).width(1.dp).fillMaxHeight()
                    .background(Color.White.copy(.14f)))
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                    val cardWidth = (maxWidth - 56.dp) / Columns
                    val cardHeight = cardWidth * 1.24f + if (timeLimited) 51.dp else 27.dp
                    val resumeWidth = (maxWidth - 24.dp) / 3
                    Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                if (showRail) "À reprendre" else heading, Modifier.weight(1f),
                                style = MaterialTheme.typography.headlineLarge, color = TextPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            if (status != null) Text(status, style = MaterialTheme.typography.titleSmall, color = TextSecondary)
                            if (!loading && !showRail && !state.catalogReadFailed) {
                                val count = navigation?.total ?: posters.size
                                val unit = if (series) "série" else "film"
                                Text(
                                    "$count $unit${if (count != 1) "s" else ""}",
                                    style = MaterialTheme.typography.titleSmall, color = TextSecondary,
                                )
                            }
                            if (!showRail && resumes.isNotEmpty()) {
                                Text("↩  À reprendre", color = CinemaFocus, style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.border(1.dp, Color.White.copy(.36f), CircleShape)
                                        .padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                            MovieFilterLabel(
                                label = if (browseOptionsAvailable) browseFilterLabel(state)
                                    else state.selectedLanguage?.let(::mediaLanguageLabel) ?: "Filtres",
                                onClick = {
                                    onPrepareBrowseOptions()
                                    showFilters = true
                                },
                                modifier = Modifier.focusRequester(filters).onPreviewKeyEvent {
                                    if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (it.key) {
                                        Key.DirectionLeft -> enterMenu = true
                                        Key.DirectionDown -> if (selection != filters) entering = true else return@onPreviewKeyEvent false
                                        else -> return@onPreviewKeyEvent false
                                    }
                                    true
                                }.focusProperties {
                                    up = tab
                                    down = if (selection == filters) FocusRequester.Default else selection
                                },
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                        if (showRail) {
                            LazyRow(
                                state = rail, horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().height(resumeWidth * .56f).then(page.cards)
                                    .onFocusChanged { railFocused = it.hasFocus },
                            ) {
                                items(resumes.size, key = { resumes[it].resumeKey }) { i ->
                                    val progress = resumes[i]
                                    val episodeImage = if (series && i == resumeIndex && onResume) {
                                        preview?.details?.resumeEpisode?.imageUrl
                                    } else null
                                    ResumeCard(
                                        progress, { onResumeSelected(progress) }, episodeImage = episodeImage,
                                        modifier = Modifier.width(resumeWidth).fillMaxHeight()
                                            .then(if (i == resumeIndex) Modifier.focusRequester(resumeFocus) else Modifier)
                                            .focusProperties {
                                                up = filters
                                                if (i == resumes.lastIndex) right = FocusRequester.Cancel
                                            }
                                            .onPreviewKeyEvent { key ->
                                                if (key.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when {
                                                    key.key == Key.DirectionLeft && i == 0 -> enterMenu = true
                                                    key.key == Key.DirectionDown && posters.isNotEmpty() -> {
                                                        onResumeAreaChanged(false)
                                                        entering = true
                                                    }
                                                    else -> return@onPreviewKeyEvent false
                                                }
                                                true
                                            }.onFocusChanged {
                                                if (it.isFocused) {
                                                    resumeId = progress.resumeKey
                                                    onResumeAreaChanged(true)
                                                }
                                            },
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            Text(heading, style = MaterialTheme.typography.headlineLarge, color = TextPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(11.dp))
                        }
                        if (posters.isEmpty()) {
                            when {
                                state.blockingError != null -> BlockingMessage(
                                    "Catalogue indisponible", "Vérifie ta connexion puis réessaie.", "Réessayer",
                                    { entering = true; onRefresh() }, movie = true,
                                )
                                loading -> BlockingMessage("Chargement du catalogue…", "Tu peux changer de rubrique.", isLoading = true)
                                state.browseOptions.filterCount > 0 -> BlockingMessage(
                                    "Aucun résultat", "Essaie une autre combinaison de filtres.", "Effacer les filtres",
                                    { onBrowseOptionsChanged(MediaBrowseOptions()); entering = true }, movie = true,
                                )
                                state.searchQuery.isNotBlank() -> BlockingMessage(
                                    "Aucun résultat", "Essaie un autre titre.", "Effacer la recherche", { onSearchChanged("") }, movie = true,
                                )
                                else -> {
                                    val all = state.selectedMenuItemId == CatalogMenuIds.ALL && state.selectedLanguage == null
                                    BlockingMessage(
                                        if (listOnly) "Ma liste est vide" else if (series) "Aucune série" else "Aucun film",
                                        if (listOnly) "Ajoute un titre à ta liste depuis sa fiche." else "Essaie une autre sélection.",
                                        if (all) "Actualiser" else "Voir tout",
                                        if (all) onRefresh else onSearchEverywhere, movie = true,
                                    )
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(Columns), state = grid,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize().then(page.cards).onFocusChanged { gridFocused = it.hasFocus },
                            ) {
                                // Keep logical row/column coordinates as the three-page window advances.
                                if (start > 0) items(start) { Spacer(Modifier.height(cardHeight)) }
                                items(posters.size, key = { posters[it].id }) { i ->
                                    val item = posters[i]
                                    val position = start + i
                                    val loaded = rememberLoadedMediaCard(kind, item.id, revision).item ?: item
                                    val opensVersions = !listOnly && item.id in state.movieVersions
                                    MediaPoster(
                                        item = loaded, opensVersions = opensVersions,
                                        progress = if (opensVersions) null else progressByPoster[item.id.toString()],
                                        favorite = item.id in state.favoriteItemIds,
                                        durationCaption = if (timeLimited) state.browseFacets?.durationById?.get(item.id)?.let {
                                            "${movieTimeLabel(it)} · Fin à ${programmeClockLabel(now + it)}"
                                        } else null,
                                        onSelect = { bounds ->
                                            if (listOnly) onListItemSelected(loaded, bounds) else onItemSelected(loaded, bounds)
                                        },
                                        onFavoriteToggled = if (opensVersions) null else ({
                                            if (listOnly) removing = item.id
                                            onFavoriteToggled(loaded)
                                        }),
                                        modifier = Modifier.height(cardHeight)
                                            .then(if (position == target) Modifier.focusRequester(posterFocus) else Modifier)
                                            .focusProperties {
                                                if (position < Columns) up = filters
                                                if (position % Columns == Columns - 1 || position == end - 1) right = FocusRequester.Cancel
                                                if (position / Columns == (end - 1) / Columns) down = FocusRequester.Cancel
                                            }
                                            .onFocusChanged {
                                                if (it.isFocused && !covered && !showFilters && !(entering && onResume)) {
                                                    posterId = item.id
                                                    posterIndex = position
                                                    navigation?.select(i, 0)
                                                    onResumeAreaChanged(false)
                                                }
                                            }
                                            .onPreviewKeyEvent { event ->
                                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                val rowPosition = pending ?: position
                                                val destination = when (event.key) {
                                                    Key.DirectionLeft -> if (position % Columns == 0) {
                                                        enterMenu = true
                                                        return@onPreviewKeyEvent true
                                                    } else position - 1
                                                    Key.DirectionRight -> if (position % Columns == Columns - 1) return@onPreviewKeyEvent true else position + 1
                                                    Key.DirectionUp -> if (rowPosition < Columns && resumes.isNotEmpty()) {
                                                        showResume()
                                                        return@onPreviewKeyEvent true
                                                    } else rowPosition - Columns
                                                    Key.DirectionDown -> rowPosition + Columns
                                                    else -> return@onPreviewKeyEvent false
                                                }
                                                when {
                                                    destination < 0 -> false
                                                    destination >= end && navigation?.next != true -> {
                                                        if (rowPosition / Columns < (end - 1) / Columns) pending = end - 1
                                                        true
                                                    }
                                                    // Default offscreen focus search can jump to the first column.
                                                    event.key == Key.DirectionDown || event.key == Key.DirectionUp ||
                                                        destination !in start until end -> {
                                                        pending = destination
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (!covered && search != null) {
                CatalogSearchShortcutHint(Modifier.align(Alignment.End).padding(bottom = 10.dp, top = 7.dp))
            }
        }
        if (showFilters) {
            DisposableEffect(Unit) { onDispose(onFinishBrowseOptions) }
            MovieFilterMenu(
                state, series = series, onMenuItemSelected = ::choose, onLanguageSelected = onLanguageSelected,
                onRefresh = onRefresh,
                browseOptionsAvailable = browseOptionsAvailable,
                onBrowseOptionsChanged = {
                    onResumeAreaChanged(false)
                    onBrowseOptionsChanged(it)
                },
                onJumpTo = { position ->
                    onResumeAreaChanged(false)
                    pending = position
                    entering = true
                },
                onDismiss = {
                    showFilters = false
                    returnToFilters = !entering
                },
            )
        }
    }
}

@Composable
internal fun ResumeCard(
    progress: PlaybackProgress,
    onClick: () -> Unit,
    modifier: Modifier,
    episodeImage: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val episode = remember(progress.title, progress.kind) { progress.episodeResumeLabel() }
    val title = remember(progress.title, episode) { mediaTitlePresentation(episode?.series ?: progress.title, null) }
    val caption = if (progress.kind == LibraryItemKind.Series) {
        listOfNotNull(episode?.code, progressText(progress)).joinToString("  ·  ")
    } else {
        val elapsed = movieTimeLabel(progress.positionMillis)
        if (progress.durationMillis > progress.positionMillis) "$elapsed sur ${movieTimeLabel(progress.durationMillis)}" else elapsed
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onClick)
            .border(if (focused) 3.dp else 1.dp, if (focused) CinemaFocus else Color.White.copy(alpha = .24f), shape)
            .padding(4.dp).clip(RoundedCornerShape(10.dp)).background(SurfaceHigh),
    ) {
        // Keep the episode still on the card after the panorama moves to its neighbor.
        var image by remember(progress.itemId, progress.imageUrl) { mutableStateOf(progress.imageUrl) }
        if (!episodeImage.isNullOrBlank()) LaunchedEffect(episodeImage) { image = episodeImage }
        image?.let {
            AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(.15f to Color.Transparent, 1f to Color.Black))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
        ) {
            Text(
                title.movieTitleWithoutYear(), color = TextPrimary, style = MaterialTheme.typography.headlineSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                caption, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            MovieProgressLine(progress, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun MovieProgressLine(progress: PlaybackProgress, modifier: Modifier = Modifier) {
    if (progress.durationMillis < 120_000L || progress.positionMillis !in 1L..progress.durationMillis) return
    val fraction = progress.positionMillis.toFloat() / progress.durationMillis
    Box(modifier.height(4.dp).background(Color.White.copy(alpha = .35f), CircleShape)) {
        Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(CinemaFocus, CircleShape))
    }
}
