package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.CatalogSearchShortcutHint
import com.popcorn.live.ui.home.Copy
import com.popcorn.live.ui.home.HomeHeader
import com.popcorn.live.ui.home.HomeTarget
import com.popcorn.live.ui.home.Honey
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.rememberProgrammeClock
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.flow.first

private const val Columns = 4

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
    sourceShelfTitle: String? = null,
    startInResume: Boolean = false,
) {
    val page = LocalCatalogPage.current
    val series = kind == MediaKind.Series
    val listOnly = state.selectedMenuItemId == CatalogMenuIds.FAVORITES
    val allTitle = if (series) "Toutes les séries" else "Tous les films"
    val heading = when {
        resumeArea -> "À reprendre"
        listOnly -> "Ma liste"
        state.selectedMenuItemId == CatalogMenuIds.ALL -> sourceShelfTitle?.takeUnless { startInResume } ?: allTitle
        else -> state.menuItems.firstOrNull { it.id == state.selectedMenuItemId }?.let { catalogMenuLabel(it.title).scopeTitle } ?: allTitle
    }
    val posters = state.moviePosters
    val resumes = state.resumeItems
    val navigation = state.movieNavigation.takeUnless { resumeArea }
    val start = navigation?.start ?: 0
    val size = if (resumeArea) resumes.size else posters.size
    val end = start + size
    val total = navigation?.total ?: size
    val now = rememberProgrammeClock()
    val loading = !state.catalogReadFailed && state.blockingError == null && size == 0 &&
        (state.isCatalogPreview || (state.categories.isEmpty() && state.metadata.lastSuccessfulRefreshAt == null))
    val progressByPoster = remember(series, resumes, state.progressByItemId) {
        if (series) resumes.associateBy { it.parentId } else state.progressByItemId
    }
    val profile = LocalCatalogProfile.current
    val search = LocalCatalogSearch.current
    val settings = remember { FocusRequester() }
    val filters = remember { FocusRequester() }
    val posterFocus = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    var filterPage by remember { mutableStateOf<MovieFilterPage?>(null) }
    var toolsFocused by remember { mutableStateOf(false) }
    var headerFocused by remember { mutableStateOf(false) }
    // A refresh can remove a conditional tool while a panel is open.
    var lastTool by remember(
        state.categories.isNotEmpty(), state.languageChoices.isNotEmpty(), resumes.isNotEmpty(),
        state.browseFacets?.letterPositions?.isNotEmpty() == true,
    ) { mutableStateOf(filters) }
    var returnToFilters by remember { mutableStateOf(false) }
    var entering by remember(covered) { mutableStateOf(!covered && search?.restoreFocus != true) }
    var pending by remember(covered, state.movieRevision) { mutableStateOf<Int?>(null) }
    var posterId by rememberSaveable { mutableStateOf<String?>(null) }
    var posterIndex by rememberSaveable { mutableIntStateOf(0) }
    fun cardKey(i: Int) = if (resumeArea) resumes[i].resumeKey else posters[i].id.toString()
    val poster = when {
        size == 0 -> -1
        posterId == null -> start
        posterIndex in start until end && cardKey(posterIndex - start) == posterId -> posterIndex
        else -> {
            val group = if (resumeArea || listOnly) null else state.movieVersions[posterId?.toIntOrNull()]
            val local = (0 until size).firstOrNull { cardKey(it) == posterId || (group != null && posters[it] in group) }
            if (local != null) start + local else posterIndex.coerceIn(start, end - 1)
        }
    }
    fun choose(id: String) {
        pending = null
        onResumeAreaChanged(id == CatalogMenuIds.RESUME)
        if (id != CatalogMenuIds.RESUME && id != state.selectedMenuItemId) onMenuItemSelected(id)
        entering = true
    }
    BackHandler(!covered && filterPage == null && (headerFocused || (toolsFocused && size > 0) || (resumeArea && !startInResume))) {
        when {
            headerFocused -> lastTool.requestFocus()
            toolsFocused && size > 0 -> entering = true
            else -> onResumeAreaChanged(false)
        }
    }
    LaunchedEffect(covered, search?.restoreFocus) {
        if (!covered && search?.restoreFocus == true) {
            search.focus.requestFocus()
            search.onFocusRestored()
        }
    }
    LaunchedEffect(returnToFilters) {
        if (returnToFilters) {
            withFrameNanos { }
            lastTool.requestFocus()
            returnToFilters = false
        }
    }
    // A requested row may not be composed yet. Only actual focus changes OK.
    val target = pending ?: poster
    LaunchedEffect(navigation) {
        if (navigation?.failed == true) pending = null
    }
    LaunchedEffect(entering, loading, pending, poster, navigation, filterPage) {
        if ((!entering && pending == null) || covered || filterPage != null) return@LaunchedEffect
        if (size == 0) {
            filters.requestFocus()
            entering = loading
            return@LaunchedEffect
        }
        if (target !in start until end) {
            when {
                target >= end && navigation?.next == true -> navigation.select(size - 1, 1)
                target < start && navigation?.previous == true -> navigation.select(0, -1)
                else -> pending = target.coerceIn(start, end - 1)
            }
            return@LaunchedEffect
        }
        snapshotFlow { grid.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        val visible = grid.layoutInfo.visibleItemsInfo
        if (visible.none { it.index == target }) {
            val row = target / Columns
            val top = if (target < visible.first().index) row else (row - 2).coerceAtLeast(0)
            grid.scrollToItem(top * Columns)
        }
        snapshotFlow { grid.layoutInfo.visibleItemsInfo }.first { items -> items.any { it.index == target } }
        withFrameNanos { }
        if (!entering && pending != target) return@LaunchedEffect
        if (!posterFocus.requestFocus()) filters.requestFocus()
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
    val revision = state.movieRevision ?: state.metadata.lastSuccessfulRefreshAt
    Box(Modifier.fillMaxSize().catalogSearchShortcut(enabled = !covered && filterPage == null).onPreviewKeyEvent {
        if (it.type == KeyEventType.KeyDown) {
            entering = false
            if (it.key != Key.DirectionUp && it.key != Key.DirectionDown) pending = null
        }
        false
    }) {
        Box(Modifier.matchParentSize().then(page.backdrop).background(
            Brush.verticalGradient(listOf(Color(0xFF1A1F2C), Color(0xFF0C0E16), Color(0xFF080912))),
        ))
        val background = when {
            covered || filterPage != null -> Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { }
            else -> Modifier
        }
        Column(Modifier.fillMaxSize().then(page.controls).then(background).padding(horizontal = 43.dp).padding(top = 18.dp)) {
            HomeHeader(
                now, null, { control ->
                    val requester = when (control) {
                        HomeTarget.Search -> search?.focus
                        HomeTarget.Profile -> profile?.focus
                        else -> settings
                    }
                    val trigger = if (requester != null && !covered) Modifier.focusRequester(requester) else Modifier
                    trigger.focusProperties { down = lastTool; up = FocusRequester.Cancel }
                }, onOpenSettings, null,
                Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(46.dp).onFocusChanged { headerFocused = it.hasFocus },
            )
            Row(
                Modifier.fillMaxWidth().then(page.title).height(58.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Copy(heading, 35, Modifier.weight(1f, fill = false))
                if (!loading && !state.catalogReadFailed && !state.isCatalogPreview) {
                    val number = remember(total) { NumberFormat.getIntegerInstance(Locale.FRANCE).format(total) }
                    val unit = if (series) "série" else "film"
                    Copy("$number $unit${if (total != 1) "s" else ""}", 19, color = Honey)
                }
                if (status != null) Copy(status, 16, color = TextSecondary)
            }
            MovieCollectionTools(
                state, series, resumeArea, browseOptionsAvailable, open = { filterPage = it },
                choose = ::choose, onSectionSelected = onSectionSelected,
                onTargetChanged = { if (!returnToFilters && filterPage == null) lastTool = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).focusRequester(filters)
                    .onFocusChanged { toolsFocused = it.hasFocus }.focusProperties { up = search?.focus ?: settings }
                    .onPreviewKeyEvent {
                        if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && size > 0) {
                            entering = true
                            true
                        } else false
                    },
            )
            Spacer(Modifier.height(9.dp))
            if (size == 0) {
                Box(Modifier.weight(1f).fillMaxWidth().focusProperties { up = lastTool }) {
                    when {
                        state.blockingError != null -> BlockingMessage(
                            "Catalogue indisponible", "Vérifie ta connexion puis réessaie.", "Réessayer",
                            { entering = true; onRefresh() }, movie = true,
                        )
                        loading -> BlockingMessage("Chargement du catalogue…", "Tu peux changer de rubrique.", isLoading = true)
                        resumeArea -> BlockingMessage(
                            "Aucune reprise", "Retrouve ici les lectures en cours.", allTitle, { choose(CatalogMenuIds.ALL) }, movie = true,
                        )
                        state.browseOptions.filterCount > 0 -> BlockingMessage(
                            "Aucun résultat", "Essaie une autre combinaison de filtres.", "Effacer les filtres",
                            { onBrowseOptionsChanged(MediaBrowseOptions()); onLanguageSelected(null); entering = true }, movie = true,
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
                }
            } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(page.cards)) {
                val cardHeight = maxHeight / 3
                LazyVerticalGrid(columns = GridCells.Fixed(Columns), state = grid, modifier = Modifier.fillMaxSize()) {
                    // Absolute coordinates survive eviction from the three-page window.
                    if (start > 0) items(start) { Spacer(Modifier.height(cardHeight)) }
                    items(size, key = { cardKey(it) }) { i ->
                        val position = start + i
                        val resume = if (resumeArea) resumes[i] else null
                        val item = if (resumeArea) null else posters[i]
                        val id = item?.id ?: resume?.resumeKey?.toIntOrNull()
                        val loaded = rememberLoadedMediaCard(kind, id, revision).item ?: item
                        val opensVersions = !listOnly && item != null && item.id in state.movieVersions
                        MovieCollectionCard(
                            item = loaded, resume = resumeArea, opensVersions = opensVersions,
                            progress = if (opensVersions) null else resume ?: progressByPoster[id.toString()],
                            favorite = !resumeArea && id in state.favoriteItemIds,
                            durationCaption = if (!resumeArea && state.browseOptions.maximumMinutes != null) {
                                state.browseFacets?.durationById?.get(id)?.let {
                                    "${movieTimeLabel(it)} · Fin à ${programmeClockLabel(now + it)}"
                                }
                            } else null,
                            onSelect = { bounds ->
                                when {
                                    resume != null -> onResumeSelected(resume)
                                    loaded != null && listOnly -> onListItemSelected(loaded, bounds)
                                    loaded != null -> onItemSelected(loaded, bounds)
                                }
                            },
                            onFavoriteToggled = if (opensVersions || resumeArea || loaded == null) null else ({
                                if (listOnly) removing = loaded.id
                                onFavoriteToggled(loaded)
                            }),
                            loadFocusDetails = loadFocusDetails,
                            visible = !covered && filterPage == null,
                            modifier = Modifier.height(cardHeight).padding(8.dp)
                                .then(if (position == target) Modifier.focusRequester(posterFocus) else Modifier)
                                .onFocusChanged {
                                    if (it.isFocused && !covered && filterPage == null) {
                                        posterId = cardKey(i)
                                        posterIndex = position
                                        navigation?.select(i, 0)
                                    }
                                }
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val rowPosition = pending ?: position
                                    val destination = when (event.key) {
                                        Key.DirectionLeft -> if (position % Columns == 0) {
                                            lastTool.requestFocus()
                                            return@onPreviewKeyEvent true
                                        } else position - 1
                                        Key.DirectionRight -> if (position % Columns == Columns - 1) return@onPreviewKeyEvent true else position + 1
                                        Key.DirectionUp -> rowPosition - Columns
                                        Key.DirectionDown -> rowPosition + Columns
                                        else -> return@onPreviewKeyEvent false
                                    }
                                    when {
                                        destination < 0 -> {
                                            pending = null
                                            lastTool.requestFocus()
                                            true
                                        }
                                        destination >= total -> {
                                            if (rowPosition / Columns < (total - 1) / Columns) pending = total - 1
                                            true
                                        }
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
            if (!covered && search != null) {
                CatalogSearchShortcutHint(Modifier.align(Alignment.End).padding(bottom = 12.dp, top = 5.dp, end = 8.dp))
            }
        }
        filterPage?.let { initial ->
            if (browseOptionsAvailable && (initial == MovieFilterPage.Main || initial == MovieFilterPage.Order)) {
                DisposableEffect(Unit) {
                    onPrepareBrowseOptions()
                    onDispose(onFinishBrowseOptions)
                }
            }
            MovieFilterMenu(
                state, series = series, initialPage = initial,
                onSectionSelected = { if (it == selectedSection) entering = true else onSectionSelected(it) },
                onMenuItemSelected = ::choose, onLanguageSelected = onLanguageSelected,
                onRefresh = onRefresh, browseOptionsAvailable = browseOptionsAvailable,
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
                    filterPage = null
                    returnToFilters = !entering
                },
            )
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
