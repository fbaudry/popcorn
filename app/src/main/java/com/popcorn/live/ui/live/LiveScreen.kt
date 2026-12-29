package com.popcorn.live.ui.live

import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.navigation.catalogCategoryEmoji
import com.popcorn.live.ui.navigation.catalogMenuLabel
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.R
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.components.CatalogTopBar
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.components.CatalogSearchShortcutHint
import com.popcorn.live.ui.home.CinemaPanorama
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.flow.first

// The TV pivot scrolls even fully visible cards, leaving two clipped rows and an extra EPG request.
private object WholeChannelRows : BringIntoViewSpec

@Composable
internal fun LiveScreen(
    state: LiveUiState,
    sportsPosters: List<SportsPoster>,
    visible: Boolean,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onMenuItemSelected: (String) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSearchEverywhere: () -> Unit,
    onRefresh: () -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    onPreviewRequestChanged: (LivePreviewRequest?) -> Unit,
    previewMode: LivePreviewMode,
    onFavoriteToggled: (LiveChannel) -> Unit,
    programmeGuides: Map<Int, LiveProgrammeGuide> = emptyMap(),
    onLoadProgrammeWindow: (List<Int>) -> Unit = {},
    openGuideRequested: Boolean = false,
    onGuideRequestConsumed: () -> Unit = {},
    guideAnchor: LiveGuideAnchor? = null,
    onAnchorConsumed: () -> Unit = {},
    onGuideSearch: ((menuId: String, label: String) -> Unit)? = null,
) {
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    var guideFromHome by rememberSaveable { mutableStateOf(false) }
    val closeGuide: () -> Unit = {
        guideOpen = false
        if (guideFromHome) onSectionSelected(AppSection.Home)
        guideFromHome = false
    }
    val surfaces = rememberSaveableStateHolder()
    LaunchedEffect(visible, openGuideRequested) {
        if (visible && openGuideRequested) {
            guideFromHome = true
            guideOpen = true
            onGuideRequestConsumed()
        }
    }
    if (guideOpen || openGuideRequested) {
        BackHandler(visible, onBack = closeGuide)
        surfaces.SaveableStateProvider("guide") {
            LiveGuideScreen(
                requestedAnchor = guideAnchor,
                onAnchorConsumed = onAnchorConsumed,
                state = state,
                guides = programmeGuides,
                visible = visible,
                onMenuItemSelected = onMenuItemSelected,
                onLoadWindow = onLoadProgrammeWindow,
                onChannelSelected = onChannelSelected,
                onFavoriteToggled = onFavoriteToggled,
                onBack = closeGuide,
                onSearch = onGuideSearch,
            )
        }
    } else {
        surfaces.SaveableStateProvider("grid") {
            LiveChannelGrid(
                state, sportsPosters, visible, selectedSection, onSectionSelected, onOpenSettings,
                onMenuItemSelected, onSearchChanged, onSearchEverywhere, onRefresh, onChannelSelected,
                onPreviewRequestChanged, previewMode, onFavoriteToggled,
                programmeGuides, onLoadProgrammeWindow, onOpenGuide = { guideOpen = true },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiveChannelGrid(
    state: LiveUiState,
    sportsPosters: List<SportsPoster>,
    visible: Boolean,
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    onMenuItemSelected: (String) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSearchEverywhere: () -> Unit,
    onRefresh: () -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    onPreviewRequestChanged: (LivePreviewRequest?) -> Unit,
    previewMode: LivePreviewMode,
    onFavoriteToggled: (LiveChannel) -> Unit,
    programmeGuides: Map<Int, LiveProgrammeGuide>,
    onLoadProgrammeWindow: (List<Int>) -> Unit,
    onOpenGuide: () -> Unit,
) = Box(Modifier.fillMaxSize()) {
    val page = LocalCatalogPage.current
    val channels = state.visibleChannels
    val filterId = state.selectedMenuItemId
    val favorites = filterId == CatalogMenuIds.FAVORITES
    val filters = rememberLazyListState()
    val activeTab = remember { FocusRequester() }
    val guideButton = remember { FocusRequester() }
    val activeFilter = remember { FocusRequester() }
    // Keep one live grid and save just the scroll offset for each visited filter.
    val scrollPositions = rememberSaveable { mutableMapOf<String, Pair<Int, Int>>() }
    val grid = key(filterId) {
        val scroll = scrollPositions[filterId]
        rememberLazyGridState(scroll?.first ?: 0, scroll?.second ?: 0)
    }
    DisposableEffect(grid) {
        onDispose { scrollPositions[filterId] = grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }
    }
    val emptyAction = remember { FocusRequester() }
    val emptyActionModifier = Modifier.focusRequester(emptyAction).focusProperties { left = activeFilter }
    val channelFocus = remember { FocusRequester() }
    val sportsFocus = remember { FocusRequester() }
    val restoringSearch = LocalCatalogSearch.current?.restoreFocus == true
    var entryFocusPending by remember(visible) { mutableStateOf(visible && !restoringSearch) }
    var returnSportsPosterId by rememberSaveable { mutableStateOf<String?>(null) }
    val selections = rememberSaveable(
        saver = Saver(save = { it.toList() }, restore = { it.toMutableStateMap() }),
    ) { mutableStateMapOf<String, Pair<Int, Int>>() }
    val selection = selections[filterId]
    var requestedFilter by rememberSaveable { mutableStateOf(filterId) }
    var menuFocused by remember { mutableStateOf(false) }
    val filterReady = requestedFilter == filterId
    val row = channels.liveRowIndex(selection?.first ?: state.firstPlayableChannelId, selection?.second ?: 0)
    val channel = channels.getOrNull(row)
    val showFavoriteGuide = favorites && channel == null && state.favoriteChannelIds.isEmpty() &&
        state.searchQuery.isBlank() && state.allChannels.isNotEmpty() &&
        !state.isRefreshing && state.blockingError == null
    val catalogMessage = when {
        channel != null || filterId != CatalogMenuIds.ALL || state.searchQuery.isNotBlank() -> null
        state.isRefreshing -> LiveCatalogMessage.Loading
        state.blockingError != null || state.metadata.lastRefreshError != null -> LiveCatalogMessage.Failed
        state.metadata.lastSuccessfulRefreshAt != null -> LiveCatalogMessage.Empty
        else -> LiveCatalogMessage.Loading
    }
    fun enterSelection() {
        if (requestedFilter != filterId || channel != null) {
            entryFocusPending = true
        } else if (catalogMessage != LiveCatalogMessage.Loading) {
            emptyAction.requestFocus()
        }
    }
    var removingFavorite by remember(visible, filterId) { mutableStateOf<Int?>(null) }
    LaunchedEffect(removingFavorite, channels) {
        val removed = removingFavorite ?: return@LaunchedEffect
        if (channels.none { it.streamId == removed }) {
            removingFavorite = null
            if (channels.isNotEmpty()) entryFocusPending = true
        }
    }
    val guide = programmeGuides[channel?.streamId]
    val now = rememberProgrammeClock(guide)
    val firstSportsPoster = sportsPosters.firstOrNull { it.channel != null }
        ?.takeIf { state.searchQuery.isBlank() && filterId == CatalogMenuIds.ALL }
    val showSports = firstSportsPoster != null
    val restoreSportsPosterId = returnSportsPosterId?.takeIf { id ->
        entryFocusPending && showSports && sportsPosters.any { it.event.id == id && it.channel != null }
    }
    val finishEntryFocus: () -> Unit = {
        entryFocusPending = false
        returnSportsPosterId = null
    }
    LaunchedEffect(visible, requestedFilter, state.menuItems, state.isInitialCatalogLoading) {
        if (!visible) return@LaunchedEffect
        val index = state.menuItems.indexOfFirst { it.id == requestedFilter }
        if (index < 0) {
            if (!state.isInitialCatalogLoading) {
                requestedFilter = CatalogMenuIds.ALL
                entryFocusPending = true
            }
            return@LaunchedEffect
        }
        onMenuItemSelected(requestedFilter)
        if (filters.layoutInfo.visibleItemsInfo.none { it.key == requestedFilter }) {
            filters.scrollToItem(if (index == 0) 0 else index + if (catalogMessage != null) 1 else 0)
        }
    }
    LaunchedEffect(visible, filterReady, channel == null, entryFocusPending) {
        if (visible && filterReady && channel == null && entryFocusPending && restoreSportsPosterId == null) {
            snapshotFlow { filters.layoutInfo.visibleItemsInfo }.first { items -> items.any { it.key == filterId } }
            activeFilter.requestFocus()
            finishEntryFocus()
        }
    }
    BackHandler(visible && menuFocused && channel != null) { entryFocusPending = true }

    val loadProgrammeWindow by rememberUpdatedState(onLoadProgrammeWindow)
    LaunchedEffect(visible, filterReady, grid, state.favoriteChannelIds, now / 60_000L) {
        if (!visible || !filterReady) return@LaunchedEffect
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int } }.collect { ids ->
            if (ids.isNotEmpty()) loadProgrammeWindow(ids.sortedByDescending { state.favoriteSourceId(it) != null })
        }
    }
    var allowPreviewAfterInput by remember(visible) { mutableStateOf(false) }
    var focusedId by remember { mutableStateOf<Int?>(null) }
    var logoBounds by remember { mutableStateOf<Pair<Int, Rect>?>(null) }
    var previewBounds by remember { mutableStateOf<Rect?>(null) }
    val preview = channel?.takeIf {
        visible && filterReady && !menuFocused && previewMode != LivePreviewMode.Off &&
            allowPreviewAfterInput && focusedId == it.streamId && LocalWindowInfo.current.isWindowFocused
    }
    val updatePreviewRequest by rememberUpdatedState(onPreviewRequestChanged)
    LaunchedEffect(preview) {
        snapshotFlow {
            val target = preview ?: return@snapshotFlow null
            val source = logoBounds?.takeIf { it.first == target.streamId }?.second ?: return@snapshotFlow null
            val destination = previewBounds ?: return@snapshotFlow null
            LivePreviewRequest(
                streamId = target.streamId,
                title = catalogDisplayTitle(target.name),
                source = source,
                destination = destination,
            )
        }.collect { updatePreviewRequest(it) }
    }
    DisposableEffect(Unit) { onDispose { updatePreviewRequest(null) } }
    Box(Modifier.matchParentSize().then(page.backdrop).background(CatalogBackground)) {
        if (showFavoriteGuide) {
            CinemaPanorama(null, reducedMotion = true)
        } else if (catalogMessage != null) {
            CinemaPanorama(null, reducedMotion = true)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to Obsidian, .32f to Obsidian.copy(alpha = .94f), .76f to Color.Transparent,
            )))
        } else if (channel != null) {
            val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
            CinemaPanorama(guide?.now(now)?.backdropUrl, reduced, selection = channel.streamId.toString(), zapping = true)
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(.21f to Color.Transparent, .39f to Obsidian.copy(alpha = .76f), 1f to Obsidian),
                ),
            )
        }
    }
    Column(
        modifier = Modifier.fillMaxSize()
            .catalogSearchShortcut(enabled = visible)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    // A long OK can send another key-down while Room is updating the list.
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        if (entryFocusPending && focusedId == null) finishEntryFocus()
                        removingFavorite = null
                    }
                    allowPreviewAfterInput = true
                }
                false
            }
            .padding(horizontal = 56.dp, vertical = 32.dp),
    ) {
        CatalogTopBar(
            selectedSection, onSectionSelected, onOpenSettings,
            selectedSectionFocus = activeTab,
            downFocus = activeFilter,
            modifier = Modifier.onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && channel != null) {
                    entryFocusPending = true
                    true
                } else false
            },
        )
        Row(
            Modifier.fillMaxWidth().then(page.controls),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveGuideAction(
                "Guide TV", onOpenGuide,
                Modifier.focusRequester(guideButton).focusProperties { up = activeTab }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown || event.key != Key.DirectionDown) return@onPreviewKeyEvent false
                        if (channel != null) enterSelection() else activeFilter.requestFocus()
                        true
                    },
            )
            CatalogSearchShortcutHint()
        }
        Column(Modifier.weight(1f).then(page.controls)) {
            val status = when {
                state.isRefreshing -> "Mise à jour…"
                state.metadata.lastRefreshError != null && channel != null -> "Catalogue conservé · Hors ligne"
                state.searchQuery.isNotBlank() -> "« ${state.searchQuery} »"
                else -> null
            }
            val fontScale = LocalDensity.current.fontScale
            val bannerHeight = 124.dp * fontScale.coerceIn(1f, 1.3f)
            if (channel != null) {
                ChannelBanner(
                    channel, guide, now, status,
                    previewModifier = Modifier.onGloballyPositioned {
                        previewBounds = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
                    },
                    modifier = Modifier.height(bannerHeight).then(page.title),
                )
            } else if (showFavoriteGuide) {
                Spacer(Modifier.height(bannerHeight))
            } else if (catalogMessage == null) {
                Text(status ?: "TV", modifier = Modifier.height(124.dp), style = MaterialTheme.typography.displayMedium, color = TextPrimary, maxLines = 1)
            }
            Spacer(Modifier.height(if (catalogMessage == null) 26.dp else 78.dp))
            Row(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = filters,
                    modifier = Modifier.fillMaxWidth(.22f).fillMaxHeight(.96f).padding(end = 12.dp)
                        .onFocusChanged { menuFocused = it.hasFocus }.focusGroup()
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                enterSelection()
                                true
                            } else false
                        },
                ) {
                    if (catalogMessage != null) {
                        item(key = "tv-heading") {
                            Text("TV", Modifier.padding(vertical = 21.dp), style = MaterialTheme.typography.displaySmall, color = TextPrimary)
                        }
                    }
                    itemsIndexed(state.menuItems, key = { _, item -> item.id }) { index, item ->
                        val selected = item.id == requestedFilter
                        LiveFilter(
                            item.title, selected,
                            Modifier.then(if (selected) Modifier.focusRequester(activeFilter) else Modifier)
                                .focusProperties {
                                    if (index == 0) up = activeTab
                                    left = guideButton
                                    if (index == state.menuItems.lastIndex) down = FocusRequester.Cancel
                                },
                            onFocus = { requestedFilter = item.id },
                            onClick = {
                                requestedFilter = item.id
                                enterSelection()
                            },
                        )
                    }
                }
                Spacer(Modifier.width(1.dp).fillMaxHeight(.96f).background(TextSecondary.copy(alpha = .22f)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    val sportsShelf: @Composable () -> Unit = {
                        SportsPosters(sportsPosters, sportsFocus, restoreSportsPosterId, finishEntryFocus) { posterId, source ->
                            selections[filterId] = source.streamId to row
                            returnSportsPosterId = posterId
                            onChannelSelected(source)
                        }
                    }
                    if (showSports && channel == null) sportsShelf()
                    when {
                        catalogMessage != null -> LiveCatalogStatus(catalogMessage, emptyActionModifier) {
                            activeFilter.requestFocus()
                            onRefresh()
                        }
                        showFavoriteGuide -> FirstFavoriteGuide(emptyActionModifier) {
                            requestedFilter = CatalogMenuIds.ALL
                            entryFocusPending = true
                        }
                        channel == null -> BlockingMessage(
                            liveEmptyTitle(state), liveEmptyMessage(state), modifier = emptyActionModifier,
                            actionLabel = when {
                                state.searchQuery.isBlank() -> "Toutes les chaînes"
                                state.selectedMenuItemId != CatalogMenuIds.ALL -> "Chercher partout"
                                else -> "Effacer la recherche"
                            },
                            onAction = {
                                when {
                                    state.searchQuery.isBlank() -> {
                                        requestedFilter = CatalogMenuIds.ALL
                                        entryFocusPending = true
                                    }
                                    state.selectedMenuItemId != CatalogMenuIds.ALL -> onSearchEverywhere()
                                    else -> onSearchChanged("")
                                }
                            },
                        )
                        else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                            val rowCount = (maxHeight / (96.dp * fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 3)
                            // Fit complete rows even at fractional TV densities. A fourth sliver would ask for 16 guides.
                            val cardHeight = with(LocalDensity.current) { (constraints.maxHeight / rowCount).toDp() }
                            val target = channel.streamId.takeIf { filterReady && entryFocusPending && restoreSportsPosterId == null }
                            LaunchedEffect(showSports) {
                                if (visible && showSports && !allowPreviewAfterInput && row < LIVE_COLUMNS && rowCount == 3) {
                                    grid.scrollToItem(0)
                                }
                            }
                            LaunchedEffect(grid, target, row, restoreSportsPosterId, showSports) {
                                if (restoreSportsPosterId != null) {
                                    grid.scrollToItem(0)
                                    return@LaunchedEffect
                                }
                                if (target == null) return@LaunchedEffect
                                snapshotFlow { grid.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
                                if (grid.layoutInfo.visibleItemsInfo.none { it.key == target }) {
                                    val start = liveGridStart(row, grid.firstVisibleItemIndex, rowCount, showSports)
                                    grid.scrollToItem(start)
                                }
                                snapshotFlow { grid.layoutInfo.visibleItemsInfo }.first { items -> items.any { it.key == target } }
                                withFrameNanos { }
                                if (channelFocus.requestFocus()) finishEntryFocus()
                            }
                            CompositionLocalProvider(LocalBringIntoViewSpec provides WholeChannelRows) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(LIVE_COLUMNS),
                                    state = grid,
                                    modifier = Modifier.fillMaxWidth().height(cardHeight * rowCount).then(page.cards),
                                ) {
                                    if (showSports) {
                                        item(key = "sports", span = { GridItemSpan(maxLineSpan) }) {
                                            Box(Modifier.height(cardHeight * 2).padding(4.dp)) { sportsShelf() }
                                        }
                                    }
                                    itemsIndexed(channels, key = { _, item -> item.streamId }) { index, item ->
                                        ChannelCard(
                                            channel = item,
                                            sources = state.sourcesByStreamId[item.streamId].orEmpty(),
                                            number = index + 1,
                                            favorite = state.favoriteSourceId(item.streamId) != null,
                                            guide = programmeGuides[item.streamId],
                                            now = now,
                                            onFavoriteToggled = {
                                                if (favorites) {
                                                    removingFavorite = item.streamId
                                                    activeFilter.requestFocus()
                                                }
                                                onFavoriteToggled(item)
                                            },
                                            onPlay = {
                                                // A fast OK may reach the old tile before focus catches up with a vertical move.
                                                val pending = if (entryFocusPending && focusedId == item.streamId) {
                                                    selections[filterId]?.let { (_, targetIndex) -> channels.getOrNull(targetIndex) }
                                                } else null
                                                onChannelSelected(pending ?: item)
                                            },
                                            logoModifier = if (index == row) {
                                                Modifier.onGloballyPositioned {
                                                    logoBounds = item.streamId to Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
                                                }
                                            } else Modifier,
                                            modifier = Modifier.height(cardHeight).padding(horizontal = 3.dp, vertical = 5.dp)
                                                .then(if (index == row) Modifier.focusRequester(channelFocus) else Modifier)
                                                .onPreviewKeyEvent { event ->
                                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                    if (event.key == Key.DirectionUp && row < LIVE_COLUMNS && firstSportsPoster != null) {
                                                        returnSportsPosterId = firstSportsPoster.event.id
                                                        entryFocusPending = true
                                                        return@onPreviewKeyEvent true
                                                    }
                                                    // Beyond the viewport Compose can focus the first composed tile of the next line.
                                                    val next = liveGridVerticalTarget(row, channels.size, event.key)
                                                        ?: return@onPreviewKeyEvent false
                                                    if (next != row) {
                                                        selections[filterId] = channels[next].streamId to next
                                                        entryFocusPending = true
                                                    }
                                                    true
                                                }
                                                .focusProperties {
                                                    if (index % LIVE_COLUMNS == 0) left = activeFilter
                                                    if ((index + 1) % LIVE_COLUMNS == 0 || index == channels.lastIndex) {
                                                        right = FocusRequester.Cancel
                                                    }
                                                    if (index < LIVE_COLUMNS && firstSportsPoster == null) {
                                                        up = guideButton
                                                    }
                                                }.onFocusChanged {
                                                    if (it.isFocused) {
                                                        selections[filterId] = item.streamId to index
                                                        focusedId = item.streamId
                                                    } else if (focusedId == item.streamId) focusedId = null
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveFilter(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().heightIn(min = 49.dp)
            .background(if (selected || focused) SurfaceHighest else Color.Transparent)
            .border(1.5.dp, if (focused) FocusSurface else Color.Transparent)
            .padding(horizontal = 8.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clickable(interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val category = remember(label) { catalogMenuLabel(label) }
        Text(remember(category) { catalogCategoryEmoji(category.title) }, fontSize = 16.sp,
            modifier = Modifier.clearAndSetSemantics { })
        Text(
            category.title, Modifier.weight(1f), color = if (selected || focused) TextPrimary else TextSecondary,
            style = CinemaStyle.ActionLabel, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        category.qualifier?.let {
            Text(it, color = TextSecondary, fontSize = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 50.dp))
        }
        Box(Modifier.size(18.dp)) {
            if (selected) Icon(painterResource(R.drawable.ic_check), null, tint = CinemaFocus)
        }
    }
}

@Composable
private fun BlockingMessage(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceLow.copy(alpha = 0.74f))
            .border(BorderStroke(1.dp, OutlineGhost), RoundedCornerShape(22.dp))
            .padding(24.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                TvActionButton(actionLabel, onAction)
            }
        }
    }
}

private fun liveEmptyTitle(state: LiveUiState): String = when {
    state.searchQuery.isNotBlank() -> "Aucun résultat"
    state.selectedMenuItemId == CatalogMenuIds.FAVORITES -> "Aucun favori"
    else -> "Aucune chaîne"
}

private fun liveEmptyMessage(state: LiveUiState): String = when {
    state.searchQuery.isNotBlank() && state.selectedMenuItemId != CatalogMenuIds.ALL ->
        "Aucun résultat dans cette sélection. Choisis « Toutes les chaînes » pour élargir la recherche."
    state.searchQuery.isNotBlank() -> "Aucune chaîne ne correspond à ta recherche dans le catalogue."
    state.selectedMenuItemId == CatalogMenuIds.FAVORITES -> "Sur une chaîne, maintiens OK pour l’ajouter aux favoris."
    else -> "Actualise le catalogue pour retrouver tes chaînes."
}
