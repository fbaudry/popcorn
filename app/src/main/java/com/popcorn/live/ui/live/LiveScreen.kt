package com.popcorn.live.ui.live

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star as OutlinedStar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.components.CatalogBody
import com.popcorn.live.ui.components.CatalogHeader
import com.popcorn.live.ui.components.CatalogSidebar
import com.popcorn.live.ui.components.CatalogTopBar
import com.popcorn.live.ui.components.RestoreGridFocus
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.components.exitLeftToCatalogSidebar
import com.popcorn.live.ui.components.requestSelectedCatalogItemFocus
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

private val ChannelCornerRadius = 15.dp
private val ChannelFavorite = Color(0xFFFFCA32)
private val ChannelActionInset = 6.dp
private val ChannelActionSize = 32.dp

private enum class DirectView(val title: String) {
    Now("En ce moment"), Channels("Chaînes"), Guide("Guide TV"),
}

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
    bodyModifier: Modifier = Modifier,
    programmeGuides: Map<Int, LiveProgrammeGuide> = emptyMap(),
    onLoadProgrammeWindow: (List<Int>) -> Unit = {},
) {
    var directView by rememberSaveable { mutableStateOf(DirectView.Now) }
    val now = rememberProgrammeClock()
    val gridState = rememberLazyGridState()
    val sportsFocus = remember { FocusRequester() }
    val lastChannelFocus = remember { FocusRequester() }
    val showSports = sportsPosters.isNotEmpty() && state.searchQuery.isBlank() && directView != DirectView.Guide
    val menuListState = rememberLazyListState()
    val selectedMenuFocus = remember { FocusRequester() }
    var allowPreviewAfterInput by remember(visible) { mutableStateOf(false) }
    var entryFocusPending by remember(visible) { mutableStateOf(visible) }
    var returnChannelId by rememberSaveable { mutableStateOf<Int?>(null) }
    var returnSportsPosterId by rememberSaveable { mutableStateOf<String?>(null) }
    var returnLastChannel by rememberSaveable { mutableStateOf(false) }
    var returnGuideTime by rememberSaveable { mutableStateOf<Long?>(null) }
    val focusScope = rememberCoroutineScope()
    var qualityChannelId by rememberSaveable { mutableStateOf<Int?>(null) }
    var lastMenuId by rememberSaveable { mutableStateOf(state.selectedMenuItemId) }
    var previewChannelId by remember { mutableStateOf<Int?>(null) }
    var gridPosition by remember { mutableStateOf<Offset?>(null) }
    var previewBounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(state.selectedMenuItemId) {
        if (lastMenuId != state.selectedMenuItemId) {
            gridState.scrollToItem(0)
            lastMenuId = state.selectedMenuItemId
        }
    }
    val visibleFavorites = state.favoriteChannelIds + state.variantsByChannelId.filterValues { variants ->
        variants.any { it.channel.streamId in state.favoriteChannelIds }
    }.keys
    val toggleVisibleFavorite: (LiveChannel) -> Unit = { channel ->
        val favorite = state.variantsByChannelId[channel.streamId]
            .orEmpty().firstOrNull { it.channel.streamId in state.favoriteChannelIds }
        onFavoriteToggled(favorite?.channel ?: channel)
    }
    val restoreSportsPosterId = returnSportsPosterId?.takeIf { id ->
        entryFocusPending && showSports && sportsPosters.any { it.event.id == id && it.channel != null }
    }
    val restoreLastChannel = entryFocusPending && returnLastChannel && state.lastLiveChannel != null
    val restoreChannelId = if (entryFocusPending && restoreSportsPosterId == null && !restoreLastChannel) {
        returnChannelId?.takeIf { id -> state.visibleChannels.any { it.streamId == id } }
            ?: state.firstPlayableChannelId
    } else {
        null
    }
    val finishEntryFocus: () -> Unit = {
        entryFocusPending = false
        returnChannelId = null
        returnSportsPosterId = null
        returnLastChannel = false
        returnGuideTime = null
    }
    fun playChannel(
        channel: LiveChannel,
        tileId: Int = channel.streamId,
        sportsPosterId: String? = null,
        fromLastChannel: Boolean = false,
        guideTime: Long? = null,
    ) {
        returnChannelId = tileId
        returnSportsPosterId = sportsPosterId
        returnLastChannel = fromLastChannel
        returnGuideTime = guideTime
        onChannelSelected(channel)
    }
    LaunchedEffect(restoreLastChannel) {
        if (restoreLastChannel) {
            withFrameNanos { }
            lastChannelFocus.requestFocus()
            finishEntryFocus()
        }
    }
    val loadProgrammeWindow by rememberUpdatedState(onLoadProgrammeWindow)
    LaunchedEffect(visible, directView, gridState, visibleFavorites, now / 60_000L) {
        if (!visible || directView != DirectView.Now) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int } }.collect { ids ->
            if (ids.isNotEmpty()) {
                val favorites = ids.filter { it in visibleFavorites }
                loadProgrammeWindow(favorites + ids.filterNot { it in visibleFavorites })
            }
        }
    }
    val previewChannel = if (
        directView != DirectView.Guide && allowPreviewAfterInput && qualityChannelId == null &&
        previewMode != LivePreviewMode.Off && LocalWindowInfo.current.isWindowFocused
    ) {
        previewChannelId?.let { id -> state.visibleChannels.firstOrNull { it.streamId == id } }
    } else {
        null
    }
    val updatePreviewRequest by rememberUpdatedState(onPreviewRequestChanged)
    LaunchedEffect(previewChannel) {
        snapshotFlow {
            val channel = previewChannel ?: return@snapshotFlow null
            val position = gridPosition ?: return@snapshotFlow null
            val destination = previewBounds ?: return@snapshotFlow null
            val tile = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
                it.key == channel.streamId
            } ?: return@snapshotFlow null

            LivePreviewRequest(
                streamId = channel.streamId,
                title = catalogDisplayTitle(channel.name),
                source = Rect(
                    offset = position + Offset(tile.offset.x.toFloat(), tile.offset.y.toFloat()),
                    size = Size(tile.size.width.toFloat(), tile.size.height.toFloat()),
                ),
                destination = destination,
            )
        }.collect { updatePreviewRequest(it) }
    }
    DisposableEffect(Unit) {
        onDispose { updatePreviewRequest(null) }
    }
    Column(
        modifier = Modifier.fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    if (entryFocusPending) finishEntryFocus()
                    allowPreviewAfterInput = true
                }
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
                    section = AppSection.Live,
                    menuItems = state.menuItems,
                    selectedMenuItemId = state.selectedMenuItemId,
                    onMenuItemSelected = onMenuItemSelected,
                    menuListState = menuListState,
                    selectedItemFocusRequester = selectedMenuFocus,
                )
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    CatalogHeader(
                        title = "Direct",
                        searchPlaceholder = "Rechercher une chaîne",
                        searchQuery = state.searchQuery,
                        searchSuggestions = state.searchSuggestions,
                        isApproximateSearch = state.isApproximateSearch,
                        searchScope = state.menuItems.firstOrNull { it.id == state.selectedMenuItemId }?.title ?: "Toutes les chaînes",
                        resultCount = state.visibleChannels.size,
                        isRefreshing = state.isRefreshing,
                        refreshError = state.metadata.lastRefreshError,
                        hasCachedCatalog = state.categories.isNotEmpty() || state.visibleChannels.isNotEmpty() ||
                            state.metadata.lastSuccessfulRefreshAt != null,
                        onSearchChanged = onSearchChanged,
                        onRefresh = onRefresh,
                        requestSearchFocusOnOpen = entryFocusPending &&
                            restoreChannelId == null && restoreSportsPosterId == null && !restoreLastChannel,
                        onSearchEverywhere = onSearchEverywhere.takeIf { state.selectedMenuItemId != CatalogMenuIds.ALL },
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        DirectView.entries.forEach { view ->
                            TvActionButton(
                                label = view.title,
                                onClick = {
                                    directView = view
                                    previewChannelId = null
                                    entryFocusPending = true
                                },
                                selected = directView == view,
                                textStyle = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        state.lastLiveChannel?.let { channel ->
                            TvActionButton(
                                label = "Dernière chaîne · ${catalogDisplayTitle(channel.name)}",
                                onClick = { playChannel(channel, fromLastChannel = true) },
                                modifier = Modifier.focusRequester(lastChannelFocus).weight(2f),
                                textStyle = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (showSports) {
                        SportsPosters(
                            posters = sportsPosters,
                            focusRequester = sportsFocus,
                            restorePosterId = restoreSportsPosterId,
                            onFocusRestored = finishEntryFocus,
                            onChannelSelected = { posterId, channel -> playChannel(channel, sportsPosterId = posterId) },
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                    when {
                        state.blockingError != null -> BlockingMessage(
                            "Catalogue indisponible", "Vérifie la connexion, puis réessaie.",
                            actionLabel = "Réessayer", onAction = onRefresh,
                        )
                        state.isInitialCatalogLoading ->
                            BlockingMessage("Chargement du catalogue", "Tes chaînes seront disponibles dans un instant.", isLoading = true)
                        state.visibleChannels.isEmpty() -> BlockingMessage(
                            liveEmptyTitle(state), liveEmptyMessage(state),
                            actionLabel = when {
                                state.searchQuery.isBlank() -> "Toutes les chaînes"
                                state.selectedMenuItemId != CatalogMenuIds.ALL -> "Chercher partout"
                                else -> "Effacer la recherche"
                            },
                            onAction = {
                                when {
                                    state.searchQuery.isBlank() -> onMenuItemSelected(CatalogMenuIds.ALL)
                                    state.selectedMenuItemId != CatalogMenuIds.ALL -> onSearchEverywhere()
                                    else -> onSearchChanged("")
                                }
                            },
                        )
                        directView == DirectView.Guide -> LiveGuideScreen(
                            channels = state.visibleChannels,
                            guides = programmeGuides,
                            now = now,
                            restoreAnchor = restoreChannelId?.let { LiveGuideAnchor(it, returnGuideTime ?: now) },
                            requestEntryFocus = entryFocusPending && !restoreLastChannel,
                            onFocusRestored = finishEntryFocus,
                            onLoadWindow = onLoadProgrammeWindow,
                            onChannelSelected = { channel, at -> playChannel(channel, guideTime = at) },
                            modifier = Modifier.weight(1f),
                        )
                        else -> ChannelGrid(
                            channels = state.visibleChannels,
                            favoriteChannelIds = visibleFavorites,
                            gridState = gridState,
                            sportsFocus = sportsFocus.takeIf { showSports && sportsPosters.any { it.channel != null } },
                            restoreChannelId = restoreChannelId,
                            onFocusRestored = finishEntryFocus,
                            onChannelSelected = { playChannel(it) },
                            onFavoriteToggled = toggleVisibleFavorite,
                            programmeGuides = programmeGuides.takeIf { directView == DirectView.Now },
                            now = now,
                            qualityChannelIds = state.variantsByChannelId.keys,
                            onQualitySelected = { qualityChannelId = it },
                            onPreviewFocusChanged = { id, isFocused ->
                                if (isFocused) {
                                    previewChannelId = id
                                } else if (previewChannelId == id) {
                                    previewChannelId = null
                                }
                            },
                            onExitLeft = {
                                focusScope.requestSelectedCatalogItemFocus(
                                    state.menuItems, state.selectedMenuItemId, menuListState, selectedMenuFocus,
                                )
                            },
                            modifier = Modifier.onGloballyPositioned { gridPosition = it.positionInRoot() },
                        )
                    }
                }
                Box(
                    Modifier.align(AbsoluteAlignment.TopRight)
                        .fillMaxWidth(0.46f)
                        .aspectRatio(16f / 9f)
                        .onGloballyPositioned {
                            previewBounds = Rect(
                                offset = it.positionInRoot(),
                                size = Size(it.size.width.toFloat(), it.size.height.toFloat()),
                            )
                        },
                )
            }
        }
    }
    val qualityChannel = qualityChannelId?.let { id -> state.visibleChannels.firstOrNull { it.streamId == id } }
    val variants = state.variantsByChannelId[qualityChannelId]
    if (qualityChannel != null && variants != null) {
        ChannelQualitiesDialog(
            channel = qualityChannel,
            variants = variants,
            onSelect = { variant ->
                qualityChannelId = null
                playChannel(variant.channel.copy(name = qualityChannel.name), tileId = qualityChannel.streamId)
            },
            onBack = {
                returnChannelId = qualityChannelId
                qualityChannelId = null
                entryFocusPending = true
            },
        )
    }

}

@Composable
private fun ChannelGrid(
    channels: List<LiveChannel>,
    favoriteChannelIds: Set<Int>,
    gridState: LazyGridState,
    sportsFocus: FocusRequester?,
    qualityChannelIds: Set<Int>,
    onQualitySelected: (Int) -> Unit,
    onExitLeft: () -> Boolean,
    restoreChannelId: Int?,
    onFocusRestored: () -> Unit,
    onPreviewFocusChanged: (Int, Boolean) -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    onFavoriteToggled: (LiveChannel) -> Unit,
    programmeGuides: Map<Int, LiveProgrammeGuide>?,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val restoreRequester = remember { FocusRequester() }
    RestoreGridFocus(
        gridState,
        channels.indexOfFirst { it.streamId == restoreChannelId },
        restoreRequester,
        onFocusRestored,
        requestKey = restoreChannelId,
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 178.dp),
        state = gridState,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
        modifier = modifier
            .fillMaxSize()
            .exitLeftToCatalogSidebar(onExitLeft),
    ) {
        items(channels, key = { it.streamId }) { channel ->
            val focusModifier = if (channel.streamId == restoreChannelId) Modifier.focusRequester(restoreRequester) else Modifier
            ChannelCard(
                channel = channel,
                isFavorite = channel.streamId in favoriteChannelIds,
                showProgrammes = programmeGuides != null,
                programmeGuide = programmeGuides?.get(channel.streamId),
                now = now,
                modifier = focusModifier.focusProperties {
                    if (sportsFocus != null && gridState.layoutInfo.visibleItemsInfo
                            .any { it.key == channel.streamId && it.row == 0 }
                    ) {
                        up = sportsFocus
                    }
                }.onFocusChanged {
                    onPreviewFocusChanged(channel.streamId, it.isFocused)
                },
                onChannelSelected = onChannelSelected,
                onFavoriteToggled = onFavoriteToggled,
                onShowQualities = if (channel.streamId in qualityChannelIds) {
                    { onQualitySelected(channel.streamId) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun ChannelCard(
    channel: LiveChannel,
    modifier: Modifier = Modifier,
    isFavorite: Boolean,
    onChannelSelected: (LiveChannel) -> Unit,
    onFavoriteToggled: (LiveChannel) -> Unit,
    onShowQualities: (() -> Unit)?,
    showProgrammes: Boolean,
    programmeGuide: LiveProgrammeGuide?,
    now: Long,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val halo = animateFloatAsState(if (focused) 1f else 0f, tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing), label = "Halo du focus")
    val shape = RoundedCornerShape(ChannelCornerRadius)
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.hasFocus }
            .aspectRatio(if (showProgrammes) 1.33f else 1.72f)
            .clip(shape)
            .background(SurfaceHigh)
            .border(if (focused) 3.dp else 1.dp, if (focused) FocusSurface else OutlineGhost, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onChannelSelected(channel) },
            )
            .focusable(interactionSource = interactionSource),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .drawBehind { drawRect(FocusSurface.copy(alpha = .10f * halo.value)) },
            ) {
                ChannelLogo(
                    name = channel.name,
                    imageUrl = channel.streamIcon,
                    modifier = Modifier
                        .padding(horizontal = ChannelActionInset + ChannelActionSize + 2.dp, vertical = 6.dp)
                        .width(190.dp)
                        .height(78.dp),
                    cornerRadius = 12.dp,
                    contentPadding = 0.dp,
                    framed = false,
                    fallbackStyle = MaterialTheme.typography.displayLarge,
                )
                if (focused && onShowQualities != null) {
                    ChannelCardButton(
                        icon = Icons.Rounded.Settings,
                        label = "Qualités de lecture",
                        onClick = onShowQualities,
                        modifier = Modifier.align(Alignment.TopStart).padding(ChannelActionInset),
                    )
                }
                if (focused) {
                    ChannelCardButton(
                        icon = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.OutlinedStar,
                        label = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                        selected = isFavorite,
                        onClick = { onFavoriteToggled(channel) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(ChannelActionInset),
                    )
                } else if (isFavorite) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = "Favori",
                        tint = ChannelFavorite,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(ChannelActionInset)
                            .size(ChannelActionSize)
                            .padding(6.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Obsidian)
                    .heightIn(min = 28.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = catalogDisplayTitle(channel.name),
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showProgrammes) {
                    val current = programmeGuide?.now(now)
                    val next = programmeGuide?.next(now)
                    Text(
                        current?.title ?: "Programme indisponible", color = TextPrimary,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        next?.let { "À suivre · ${it.title}" } ?: "Horaires indisponibles",
                        color = TextSecondary, style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (current != null) {
                        LinearProgressIndicator(
                            progress = { current.progressAt(now) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(2.dp),
                            color = Accent, trackColor = SurfaceHighest,
                        )
                    } else Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun ChannelCardButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(9.dp)
    val backgroundColor = when {
        focused -> SurfaceHighest
        selected -> Obsidian.copy(alpha = 0.66f)
        else -> Color.Black.copy(alpha = 0.52f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(ChannelActionSize)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .focusable(interactionSource = interactionSource)
            .semantics {
                contentDescription = label
            }
            .padding(2.dp)
            .background(backgroundColor, shape)
            .border(1.5.dp, if (focused) FocusSurface else Color.Transparent, shape),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) ChannelFavorite else if (focused) TextPrimary else TextSecondary,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ChannelQualitiesDialog(
    channel: LiveChannel,
    variants: List<LiveChannelVariant>,
    onSelect: (LiveChannelVariant) -> Unit,
    onBack: () -> Unit,
) {
    val firstOption = remember { FocusRequester() }
    val labels = remember(variants) {
        val counts = variants.groupingBy { it.qualityLabel }.eachCount()
        val occurrences = mutableMapOf<String, Int>()
        variants.mapIndexed { index, variant ->
            val quality = variant.qualityLabel
            val occurrence = (occurrences[quality] ?: 0) + 1
            occurrences[quality] = occurrence
            val label = if (counts.getValue(quality) > 1) "$quality · Flux $occurrence" else quality
            if (index == 0) "$label (par défaut)" else label
        }
    }
    Dialog(onDismissRequest = onBack) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(SurfaceLow)
                .padding(20.dp),
        ) {
            Text(
                text = catalogDisplayTitle(channel.name),
                color = TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text("Qualité de lecture", color = TextSecondary)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 245.dp),
            ) {
                itemsIndexed(variants, key = { _, variant -> variant.channel.streamId }) { index, variant ->
                    TvActionButton(
                        label = labels[index],
                        onClick = { onSelect(variant) },
                        modifier = Modifier.fillMaxWidth().then(
                            if (index == 0) Modifier.focusRequester(firstOption) else Modifier,
                        ),
                    )
                }
            }
            TvActionButton("Annuler", onBack, Modifier.fillMaxWidth())
        }
        LaunchedEffect(Unit) { firstOption.requestFocus() }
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
            .border(BorderStroke(1.dp, OutlineGhost), RoundedCornerShape(22.dp))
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
    state.selectedMenuItemId == CatalogMenuIds.FAVORITES -> "Ajoute des chaînes avec l'étoile pour les retrouver ici."
    else -> "Rafraîchis le catalogue Xtream ou choisis une autre catégorie."
}
