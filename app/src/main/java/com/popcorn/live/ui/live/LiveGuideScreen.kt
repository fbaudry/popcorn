package com.popcorn.live.ui.live

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.components.cinemaTileFocus
import com.popcorn.live.ui.home.HomeLayer
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal data class LiveGuideAnchor(val streamId: Int, val atMillis: Long)

// A search in a bouquet or favorites can refer to a secondary quality of the station.
internal fun LiveUiState.guideStationId(streamId: Int): Int =
    sourcesByStreamId[streamId]?.firstOrNull()?.channel?.streamId ?: streamId

internal data class LiveGuideSlot(val start: Long, val end: Long, val programme: LiveProgramme?) {
    fun contains(time: Long): Boolean = time in start until end
}

internal fun liveGuideSlots(programmes: List<LiveProgramme>, start: Long, end: Long): List<LiveGuideSlot> =
    buildList {
        var cursor = start
        programmes.asSequence()
            .filter { it.startAtMillis < end && it.endAtMillis > start && it.endAtMillis > it.startAtMillis }
            .sortedBy { it.startAtMillis }
            .forEach { programme ->
                val from = maxOf(programme.startAtMillis, cursor)
                val to = minOf(programme.endAtMillis, end)
                if (to > from) {
                    if (from > cursor) add(LiveGuideSlot(cursor, from, null))
                    add(LiveGuideSlot(from, to, programme))
                    cursor = to
                }
            }
        if (cursor < end) add(LiveGuideSlot(cursor, end, null))
    }

internal fun guideDetailsAt(programmes: List<LiveProgramme>, at: Long, now: Long): LiveProgramme? {
    val target = liveGuideSlots(programmes, at, at + 1).single().programme ?: return null
    return target.takeUnless { now in it.startAtMillis until it.endAtMillis }
}

// Resolve horizontal navigation against the full schedule, including programmes
// outside the visible 2 h 30 window. Vertical moves retain the same instant.
internal fun adjacentGuideTime(
    programmes: List<LiveProgramme>,
    at: Long,
    now: Long,
    direction: Int,
): Long {
    if (programmes.isEmpty()) return at
    val slots = liveGuideSlots(
        programmes,
        minOf(at, now, programmes.minOf { it.startAtMillis }),
        maxOf(at + 1, now + 1, programmes.maxOf { it.endAtMillis }),
    )
    val index = slots.indexOfFirst { it.contains(at) }
    val slot = slots.getOrNull(index + direction) ?: return at
    return if (slot.contains(now)) now else slot.start
}

private val GuideInset = 22.dp
private val GuideHeaderHeight = 54.dp
private val GuideHeadingGap = 53.dp
internal val GuideHeadingTop = GuideInset + GuideHeaderHeight + GuideHeadingGap

@Composable
internal fun LiveGuideScreen(
    state: LiveUiState,
    guides: Map<Int, LiveProgrammeGuide>,
    visible: Boolean,
    onMenuItemSelected: (String) -> Unit,
    onLoadWindow: (List<Int>) -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    onFavoriteToggled: (LiveChannel) -> Unit,
    onBack: () -> Unit,
    upToHome: Boolean,
    onSearch: ((menuId: String, label: String) -> Unit)?,
    requestedAnchor: LiveGuideAnchor? = null,
    onAnchorConsumed: () -> Unit = {},
) {
    val channels = state.visibleChannels
    var selectedId by rememberSaveable { mutableStateOf(state.firstPlayableChannelId) }
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val row = channels.liveRowIndex(selectedId, selectedIndex)
    val now = rememberProgrammeClock(null)
    var requestedFilter by rememberSaveable { mutableStateOf(state.selectedMenuItemId) }
    val filterIndex = state.menuItems.indexOfFirst { it.id == requestedFilter }.coerceAtLeast(0)
    val filter = state.menuItems[filterIndex]
    val rail = rememberLazyListState(initialFirstVisibleItemIndex = (filterIndex - 1).coerceAtLeast(0))
    val activeFilter = remember { FocusRequester() }
    val rowFocus = remember { FocusRequester() }
    val todayFocus = remember { FocusRequester() }
    val filtersFocused = remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val search = LocalCatalogSearch.current
    var restoreRow by remember(visible) { mutableStateOf(visible && search?.restoreFocus != true) }
    var selectedTime by rememberSaveable { mutableStateOf<Long?>(null) }
    var searchByShortcut by rememberSaveable { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<Int?>(null) }
    fun toggleFavorite(item: LiveChannel) {
        if (filter.id == CatalogMenuIds.FAVORITES && state.favoriteSourceId(item.streamId) != null) {
            pendingRemoval = item.streamId
        }
        onFavoriteToggled(item)
    }
    LaunchedEffect(pendingRemoval, channels) {
        if (pendingRemoval != null && channels.none { it.streamId == pendingRemoval }) {
            pendingRemoval = null
            restoreRow = true
        }
    }
    LaunchedEffect(visible, requestedAnchor, state.selectedMenuItemId, channels) {
        val anchor = requestedAnchor ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        requestedFilter = CatalogMenuIds.ALL
        if (state.selectedMenuItemId == CatalogMenuIds.ALL && channels.isNotEmpty()) {
            val stationId = state.guideStationId(anchor.streamId)
            val index = channels.indexOfFirst { it.streamId == stationId }
            if (index >= 0) {
                selectedId = stationId
                selectedIndex = index
                selectedTime = anchor.atMillis
            }
            restoreRow = true
            onAnchorConsumed()
        }
    }
    fun openSearch(shortcut: Boolean) {
        searchByShortcut = shortcut
        if (onSearch != null) onSearch(filter.id, filter.title)
        else search?.open?.invoke()
    }
    val canSearch = onSearch != null || search != null
    LaunchedEffect(visible, filter.id) {
        if (!visible) return@LaunchedEffect
        onMenuItemSelected(if (requestedAnchor != null) CatalogMenuIds.ALL else filter.id)
    }
    LaunchedEffect(visible, filterIndex) {
        if (!visible) return@LaunchedEffect
        val items = snapshotFlow { rail.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        val selected = items.firstOrNull { it.key == filter.id }
        if (selected == null) {
            rail.animateScrollToItem(filterIndex)
        } else {
            val middle = rail.layoutInfo.viewportSize.width * .47f
            rail.animateScrollBy(selected.offset + selected.size / 2f - middle, tween(320, easing = PopcornMotion.Easing))
        }
    }
    LaunchedEffect(visible, search?.restoreFocus) {
        if (visible && search?.restoreFocus == true) {
            withFrameNanos { }
            if (searchByShortcut && channels.isNotEmpty()) restoreRow = true
            else search.focus.requestFocus()
            searchByShortcut = false
            search.onFocusRestored()
        }
    }
    val filterReady = filter.id == state.selectedMenuItemId
    LaunchedEffect(visible, filterReady, channels.isEmpty()) {
        if (visible && filterReady && channels.isEmpty() && search?.restoreFocus != true) {
            snapshotFlow { rail.layoutInfo.visibleItemsInfo }.first { items -> items.any { it.key == filter.id } }
            withFrameNanos { }
            if (activeFilter.requestFocus()) restoreRow = false
        }
    }
    val page = LocalCatalogPage.current
    val transition = page.guideTravel
    val chrome = transition?.layer(HomeLayer.Banner) ?: Modifier
    val rows = transition?.layer(HomeLayer.Rows) ?: Modifier
    Column(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Obsidian, alpha = transition?.guideShade ?: 1f)
        }
            .then(page.controls)
            .onRemoteHold(
                key = Key.DirectionUp,
                enabled = visible && (canSearch || upToHome),
                onShortPress = {
                    if (upToHome && filtersFocused.value) onBack()
                    else focusManager.moveFocus(FocusDirection.Up)
                },
                onLongPress = {
                    if (canSearch) openSearch(shortcut = true)
                    else focusManager.moveFocus(FocusDirection.Up)
                },
            )
            .padding(horizontal = 55.68.dp, vertical = GuideInset),
    ) {
        Row(
            Modifier.fillMaxWidth().height(GuideHeaderHeight).then(chrome),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PopcornBrand(Modifier.width(168.dp).height(50.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                LiveGuideAction("↑  Accueil", onBack, Modifier.focusRequester(todayFocus).focusProperties { down = activeFilter })
            }
            if (canSearch) {
                LiveGuideAction(
                    "Rechercher", { openSearch(shortcut = false) },
                    modifier = Modifier.then(search?.let { Modifier.focusRequester(it.focus) } ?: Modifier)
                        .focusProperties { down = activeFilter },
                )
            }
            Text(programmeClockLabel(now), color = TextPrimary, fontSize = 21.sp)
        }
        Spacer(Modifier.height(GuideHeadingGap))
        Row(Modifier.fillMaxWidth().height(50.dp).then(rows), verticalAlignment = Alignment.CenterVertically) {
            Text("Guide TV", color = TextPrimary, style = MaterialTheme.typography.displayMedium,
                fontSize = 46.sp, letterSpacing = (-2).sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(27.dp))
            Text(if (channels.isEmpty()) "0 chaîne" else "${row + 1} / ${channels.size}",
                color = TextSecondary, fontSize = 18.sp)
        }
        Spacer(Modifier.height(19.dp))
        LazyRow(
            state = rail,
            modifier = Modifier.fillMaxWidth().then(rows)
                .onFocusChanged { filtersFocused.value = it.hasFocus }
                .focusGroup()
                .onPreviewKeyEvent { event ->
                    if (event.key != Key.DirectionDown || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (channels.isNotEmpty() || !filterReady) restoreRow = true
                    true
                },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(state.menuItems, key = { _, item -> item.id }) { index, item ->
                val selected = item.id == filter.id
                LiveGuideAction(
                    label = when (item.id) {
                        CatalogMenuIds.ALL -> "Toutes"
                        CatalogMenuIds.FAVORITES -> "★ Favoris"
                        else -> item.title
                    },
                    onClick = {
                        requestedFilter = item.id
                        restoreRow = true
                    },
                    modifier = Modifier.then(if (selected) Modifier.focusRequester(activeFilter) else Modifier)
                        .focusProperties {
                            up = todayFocus
                            if (index == 0) left = FocusRequester.Cancel
                            if (index == state.menuItems.lastIndex) right = FocusRequester.Cancel
                        }.onFocusChanged { if (it.isFocused) { requestedFilter = item.id; selectedTime = null } },
                    selected = selected,
                )
            }
        }
        if (channels.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().then(rows), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        state.isInitialCatalogLoading || state.isRefreshing -> "Chargement des chaînes…"
                        state.blockingError != null -> "Catalogue indisponible"
                        filter.id == CatalogMenuIds.FAVORITES -> "Aucune chaîne favorite. Choisissez une chaîne, puis maintenez OK."
                        else -> "Aucune chaîne dans cette catégorie"
                    },
                    color = TextSecondary, style = MaterialTheme.typography.titleLarge,
                )
            }
        } else {
            LiveGuideSchedule(
                channels = channels,
                guides = guides,
                now = now,
                row = row,
                onRowSelected = { index ->
                    selectedId = channels[index].streamId
                    selectedIndex = index
                },
                activeFilter = activeFilter,
                rowFocus = rowFocus,
                currentSelectedTime = { selectedTime },
                onTimeSelected = { selectedTime = it },
                visible = visible,
                requestEntryFocus = restoreRow && visible && filterReady,
                onFocusRestored = { restoreRow = false },
                onLoadWindow = onLoadWindow,
                onChannelSelected = onChannelSelected,
                isFavorite = { state.favoriteSourceId(it.streamId) != null },
                onFavoriteToggled = ::toggleFavorite,
                modifier = Modifier.weight(1f).then(rows),
            )
        }
        Row(Modifier.fillMaxWidth().then(chrome), horizontalArrangement = Arrangement.SpaceBetween) {
            if (canSearch) {
                Text("Maintenir ↑ pour rechercher", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
            }
            if (channels.isNotEmpty()) {
                Text("Maintenir OK pour les favoris", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun LiveGuideSchedule(
    channels: List<LiveChannel>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    row: Int,
    onRowSelected: (Int) -> Unit,
    activeFilter: FocusRequester,
    rowFocus: FocusRequester,
    currentSelectedTime: () -> Long?,
    onTimeSelected: (Long?) -> Unit,
    visible: Boolean,
    requestEntryFocus: Boolean,
    onFocusRestored: () -> Unit,
    onLoadWindow: (List<Int>) -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    isFavorite: (LiveChannel) -> Boolean,
    onFavoriteToggled: (LiveChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (row - 2).coerceAtLeast(0))
    var returnToRow by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<Pair<LiveGuideAnchor, LiveProgramme>?>(null) }
    val channel = channels[row]
    val at = currentSelectedTime() ?: now
    var station by rememberSaveable { mutableStateOf(false) }
    val loadWindow by rememberUpdatedState(onLoadWindow)
    LaunchedEffect(visible, list, now / 60_000L) {
        if (!visible) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int } }.collect { ids ->
            if (ids.isNotEmpty()) loadWindow(ids)
        }
    }
    RestoreLiveRow(list, channel.streamId.takeIf { visible && (requestEntryFocus || returnToRow) }, row, rowFocus) {
        returnToRow = false
        onFocusRestored()
    }
    Column(modifier.padding(top = 21.dp)) {
        Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(10.24.dp)) {
            listOf("Chaînes" to .19f, "En ce moment" to .42f, "À suivre" to .3725f).forEach { (text, weight) ->
                Text(text, Modifier.weight(weight), color = if (text == "En ce moment") TextPrimary else TextSecondary,
                    fontSize = 17.8.sp, maxLines = 1)
            }
        }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxWidth().height(280.58.dp),
        ) {
            itemsIndexed(channels, key = { _, item -> item.streamId }) { index, item ->
                val name = remember(item.name) { catalogDisplayTitle(item.name) }
                val guide = guides[item.streamId]
                val current = guide?.now(now)
                val following = guide?.now(at)?.takeIf { at > now } ?: guide?.next(now)
                var focused by remember { mutableStateOf(false) }
                val favorite = isFavorite(item)
                val toggle = { onFavoriteToggled(item) }
                val activate = {
                    val time = currentSelectedTime() ?: now
                    val requested = guideDetailsAt(guide?.programmes.orEmpty(), time, now)
                    when {
                        station -> toggle()
                        requested == null -> onChannelSelected(item)
                        else -> details = LiveGuideAnchor(item.streamId, time) to requested
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(70.145.dp)
                        .then(if (index == row) Modifier.focusRequester(rowFocus) else Modifier)
                        .focusProperties { if (index == 0) up = activeFilter }
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) onRowSelected(index)
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.DirectionLeft -> if (currentSelectedTime() == null) station = true else onTimeSelected(null)
                                Key.DirectionRight -> if (station) station = false else {
                                    val next = guide?.next(currentSelectedTime() ?: now)
                                    if (next != null) onTimeSelected(next.startAtMillis)
                                }
                                else -> return@onPreviewKeyEvent false
                            }
                            true
                        }
                        .onRemoteHold(Key.DirectionCenter, enabled = visible && focused,
                            onShortPress = activate, onLongPress = toggle)
                        .combinedClickable(role = Role.Button, indication = null, interactionSource = null,
                            onClickLabel = if (station) favoriteActionLabel(favorite) else if (at == now) "Regarder" else "Détails",
                            onLongClickLabel = favoriteActionLabel(favorite), onLongClick = toggle, onClick = activate)
                        .semantics {
                            contentDescription = listOfNotNull(name, "Favorite".takeIf { favorite },
                                if (station) favoriteActionLabel(favorite) else current?.title ?: "Horaires indisponibles",
                                following?.title).joinToString(" · ")
                        },
                    horizontalArrangement = Arrangement.spacedBy(10.24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(.19f).height(60.54.dp).cinemaTileFocus(focused && station, 0.dp, 1f)
                            .clearAndSetSemantics { },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Text(if (favorite) "★" else "☆", color = if (favorite) LiveFavoriteColor else TextSecondary,
                            fontSize = 24.sp)
                        ChannelLogo(name, item.streamIcon, Modifier.width(55.dp).height(40.dp), contentPadding = 3.dp)
                        Text(name, Modifier.weight(1f), color = TextPrimary, fontSize = 18.5.sp, lineHeight = 19.5.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column(
                        Modifier.weight(.42f).height(60.54.dp)
                            .cinemaTileFocus(focused && !station && at == now, 0.dp, 1f)
                            .background(Color(0xFF282F39)).drawWithContent {
                                drawContent()
                                if (current != null) drawRect(Color(0xFFACBCCF), Offset(0f, size.height - 3.dp.toPx()),
                                    androidx.compose.ui.geometry.Size(size.width * current.progressAt(now), 3.dp.toPx()))
                            }.padding(horizontal = 15.6.dp).clearAndSetSemantics { },
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(current?.title ?: if (guide?.isLoading == true) "Chargement…" else "Programme indisponible",
                            color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontSize = 19.5.sp, lineHeight = 22.sp)
                        if (current != null) Text(programmeTimeRange(current), color = TextSecondary, fontSize = 15.sp,
                            lineHeight = 18.sp, maxLines = 1)
                    }
                    Row(
                        Modifier.weight(.3725f).height(60.54.dp)
                            .cinemaTileFocus(focused && !station && at > now, 0.dp, 1f)
                            .background(Color(0xFF1C2028)).padding(horizontal = 15.6.dp).clearAndSetSemantics { },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (following != null) Text(programmeClockLabel(following.startAtMillis), color = TextSecondary,
                            fontSize = 18.sp)
                        Text(following?.title ?: "—", color = Color(0xFFD8DFE8), fontSize = 19.sp, maxLines = 1,
                            fontWeight = FontWeight.SemiBold, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    val (anchor, programme) = details ?: return
    val detailRow = channels.indexOfFirst { it.streamId == anchor.streamId }
    val openingRow = remember(anchor) { detailRow }
    val detailChannel = channels.getOrNull(detailRow)
    if (detailChannel == null) {
        SideEffect {
            details = null
            onRowSelected(openingRow.coerceIn(0, channels.lastIndex))
            returnToRow = true
        }
    } else {
        val close = remember { FocusRequester() }
        val dismiss = {
            details = null
            onTimeSelected(anchor.atMillis)
            returnToRow = true
        }
        Dialog(onDismissRequest = dismiss) {
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.width(420.dp)
                    .background(SurfaceLow)
                    .padding(20.dp)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val amount = when (event.key) {
                            Key.DirectionDown -> 160f
                            Key.DirectionUp -> -160f
                            else -> return@onPreviewKeyEvent false
                        }
                        scope.launch { scroll.animateScrollBy(amount) }
                        true
                    },
            ) {
                Text(
                    "${catalogDisplayTitle(detailChannel.name)} · ${programmeTimeRange(programme)}",
                    color = TextSecondary, style = MaterialTheme.typography.titleSmall,
                )
                Column(
                    Modifier.heightIn(max = 245.dp).verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(programme.title, color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
                    programme.description?.let {
                        Text(it, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveGuideAction("Retour au guide", dismiss, Modifier.focusRequester(close))
                    LiveGuideAction("Voir le direct", {
                        details = null
                        onChannelSelected(detailChannel)
                    })
                }
            }
            LaunchedEffect(Unit) { close.requestFocus() }
        }
    }
}

internal val LiveFavoriteColor = Color(0xFFFFDC86)

internal fun favoriteActionLabel(favorite: Boolean): String =
    if (favorite) "Retirer des favoris" else "Ajouter aux favoris"

@Composable
internal fun LiveGuideAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    description: String = label,
    foreground: Color = TextPrimary,
) {
    var focused by remember { mutableStateOf(false) }
    val scale = animateFloatAsState(
        if (focused) 1f else .97f,
        tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing),
        label = "Commande du guide",
    )
    Box(
        modifier.widthIn(min = 40.dp, max = 235.dp).heightIn(min = 46.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, indication = null, interactionSource = null, onClick = onClick)
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .border(1.dp, if (focused) FocusSurface.copy(alpha = .35f) else Color.Transparent)
            .padding(1.dp)
            .background(if (selected) Color(0xFFD3DCE4) else Color(0x15FFFFFF))
            .border(1.dp, if (focused || selected) FocusSurface else OutlineGhost)
            .padding(horizontal = 19.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = foreground)
        else Text(label, modifier = Modifier.clearAndSetSemantics { }, color = if (selected) Color(0xFF0D0E11) else foreground, fontSize = 19.sp, style = MaterialTheme.typography.titleMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
