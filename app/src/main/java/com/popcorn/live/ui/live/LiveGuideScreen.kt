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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.LocalCatalogPage
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.AccentDeep
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal data class LiveGuideAnchor(val streamId: Int, val atMillis: Long)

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
    onSearch: ((menuId: String, label: String) -> Unit)?,
) {
    val channels = state.visibleChannels
    var selectedId by rememberSaveable { mutableStateOf(state.firstPlayableChannelId) }
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val row = channels.liveRowIndex(selectedId, selectedIndex)
    val channel = channels.getOrNull(row)
    val now = rememberProgrammeClock(null)
    var requestedFilter by rememberSaveable { mutableStateOf(state.selectedMenuItemId) }
    val filterIndex = state.menuItems.indexOfFirst { it.id == requestedFilter }.coerceAtLeast(0)
    val filter = state.menuItems[filterIndex]
    val rail = rememberLazyListState(initialFirstVisibleItemIndex = (filterIndex - 1).coerceAtLeast(0))
    val activeFilter = remember { FocusRequester() }
    val rowFocus = remember { FocusRequester() }
    val todayFocus = remember { FocusRequester() }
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
    val day = remember((selectedTime ?: now) / GUIDE_STEP) {
        SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(Date(selectedTime ?: now))
            .replaceFirstChar { it.titlecase(Locale.FRANCE) }
    }
    fun openSearch(shortcut: Boolean) {
        searchByShortcut = shortcut
        if (onSearch != null) onSearch(filter.id, filter.title)
        else search?.open?.invoke()
    }
    val canSearch = onSearch != null || search != null
    LaunchedEffect(visible, filter.id) {
        if (!visible) return@LaunchedEffect
        onMenuItemSelected(filter.id)
    }
    LaunchedEffect(visible, filterIndex) {
        if (!visible) return@LaunchedEffect
        val items = snapshotFlow { rail.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        if (items.none { it.key == filter.id }) {
            rail.animateScrollToItem(filterIndex)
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
    Column(
        Modifier.fillMaxSize().background(Obsidian).then(page.controls)
            .onRemoteHold(
                key = Key.DirectionUp,
                enabled = visible && canSearch,
                onShortPress = { focusManager.moveFocus(FocusDirection.Up) },
                onLongPress = { openSearch(shortcut = true) },
            )
            .padding(horizontal = 56.dp, vertical = 26.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LiveGuideAction("Retour", onBack, Modifier.focusProperties { down = activeFilter },
                icon = Icons.AutoMirrored.Rounded.ArrowBack)
            Text("Guide TV", Modifier.weight(1f), style = MaterialTheme.typography.displayMedium, color = TextPrimary)
            Text(day, color = TextSecondary, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            LiveGuideAction("Maintenant", {
                selectedTime = null
                restoreRow = true
            }, Modifier.focusRequester(todayFocus).focusProperties { down = activeFilter })
            if (channel != null) {
                val favorite = state.favoriteSourceId(channel.streamId) != null
                LiveGuideAction(
                    if (favorite) "★" else "☆",
                    { toggleFavorite(channel) },
                    modifier = Modifier.focusProperties { down = activeFilter },
                    description = "${favoriteActionLabel(favorite)} · ${catalogDisplayTitle(channel.name)}",
                    foreground = if (favorite) LiveFavoriteColor else TextPrimary,
                )
            }
            if (canSearch) {
                LiveGuideAction(
                    "Rechercher", { openSearch(shortcut = false) },
                    modifier = Modifier.then(search?.let { Modifier.focusRequester(it.focus) } ?: Modifier)
                        .focusProperties { down = activeFilter },
                    icon = Icons.Rounded.Search,
                )
            }
        }
        LazyRow(
            state = rail,
            modifier = Modifier.fillMaxWidth().focusGroup().onPreviewKeyEvent { event ->
                if (event.key != Key.DirectionDown || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (channels.isNotEmpty() || !filterReady) restoreRow = true
                true
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        }.onFocusChanged { if (it.isFocused) requestedFilter = item.id },
                    selected = selected,
                )
            }
        }
        if (channels.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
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
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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
    val start = at / GUIDE_STEP * GUIDE_STEP - GUIDE_STEP
    val end = start + GUIDE_SPAN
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
    val selectedSlot = liveGuideSlots(guides[channel.streamId]?.programmes.orEmpty(), start, end).first { it.contains(at) }
    val headerWidth = 186.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Chaînes", Modifier.width(headerWidth), color = TextSecondary, style = MaterialTheme.typography.titleMedium)
            repeat((GUIDE_SPAN / GUIDE_STEP).toInt()) { step ->
                Text(
                    programmeClockLabel(start + step * GUIDE_STEP),
                    modifier = Modifier.weight(1f),
                    color = TextSecondary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rowHeight = ((maxHeight - 24.dp) / 5).coerceAtLeast(52.dp)
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxWidth().drawWithContent {
                    drawContent()
                    if (now in start until end) {
                        val x = headerWidth.toPx() + (size.width - headerWidth.toPx()) * ((now - start).toFloat() / GUIDE_SPAN)
                        drawLine(LiveRed.copy(alpha = .78f), Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
                        drawCircle(LiveRed, 4.dp.toPx(), Offset(x, 0f))
                    }
                },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(channels, key = { _, item -> item.streamId }) { index, item ->
                    val name = catalogDisplayTitle(item.name)
                    val guide = guides[item.streamId]
                    val slots = remember(guide?.programmes, start) {
                        liveGuideSlots(guide?.programmes.orEmpty(), start, end)
                    }
                    val slot = slots.first { it.contains(at) }
                    val programme = slot.programme
                    val playable = programme == null || slot.contains(now)
                    var focused by remember { mutableStateOf(false) }
                    val activate: () -> Unit = {
                        // OK can follow a horizontal move before Compose has redrawn the row.
                        val target = currentSelectedTime() ?: now
                        val requested = guideDetailsAt(guide?.programmes.orEmpty(), target, now)
                        if (requested == null) onChannelSelected(item)
                        else {
                            onTimeSelected(target)
                            details = LiveGuideAnchor(item.streamId, target) to requested
                        }
                    }
                    val toggle: () -> Unit = { onFavoriteToggled(item) }
                    // The row owns focus so that incoming EPG cells never replace the focus target.
                    Row(
                        Modifier.fillMaxWidth().height(rowHeight)
                            .then(if (index == row) Modifier.focusRequester(rowFocus) else Modifier)
                            .focusProperties { if (index == 0) up = activeFilter }
                            .onFocusChanged {
                                focused = it.isFocused
                                if (focused) onRowSelected(index)
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val direction = when (event.key) {
                                    Key.DirectionLeft -> -1
                                    Key.DirectionRight -> 1
                                    else -> return@onPreviewKeyEvent false
                                }
                                val time = adjacentGuideTime(guide?.programmes.orEmpty(), currentSelectedTime() ?: now, now, direction)
                                onTimeSelected(time.takeUnless { it == now })
                                true
                            }
                            .onRemoteHold(
                                Key.DirectionCenter, enabled = visible && focused,
                                onShortPress = activate, onLongPress = toggle,
                            )
                            .combinedClickable(
                                role = Role.Button, indication = null, interactionSource = null,
                                onClickLabel = if (playable) "Regarder la chaîne" else "Détails",
                                onLongClickLabel = favoriteActionLabel(isFavorite(item)),
                                onLongClick = toggle, onClick = activate,
                            )
                            .semantics {
                                contentDescription = listOfNotNull(
                                    name, "Favorite".takeIf { isFavorite(item) },
                                    programme?.title ?: "Horaires indisponibles", programme?.let(::programmeTimeRange),
                                ).joinToString(" · ")
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.width(headerWidth).padding(end = 12.dp).clearAndSetSemantics { },
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChannelLogo(name, item.streamIcon, Modifier.width(56.dp).height(40.dp), contentPadding = 3.dp)
                            Text(
                                name, color = TextPrimary, style = MaterialTheme.typography.titleMedium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            if (isFavorite(item)) {
                                Text("★", color = LiveFavoriteColor, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { }) {
                            val timelineWidth = maxWidth
                            slots.forEach { cell ->
                                val left = timelineWidth * ((cell.start - start).toFloat() / GUIDE_SPAN)
                                val width = timelineWidth * ((cell.end - cell.start).toFloat() / GUIDE_SPAN)
                                val active = focused && cell.contains(at)
                                val background = when {
                                    active -> AccentDeep
                                    cell.contains(now) -> SurfaceHigh
                                    else -> SurfaceLow
                                }
                                val scale by animateFloatAsState(
                                    if (active) 1f else .98f,
                                    tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing),
                                    label = "Cellule du guide",
                                )
                                Column(
                                    Modifier.offset(x = left).width(width).fillMaxHeight().padding(end = 3.dp)
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .border(1.dp, if (active) FocusSurface.copy(alpha = .35f) else Color.Transparent)
                                        .padding(1.dp).background(background)
                                        .border(1.dp, if (active) FocusSurface else OutlineGhost)
                                        .padding(horizontal = 9.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    if (width > 45.dp) {
                                        Text(
                                            cell.programme?.title ?: if (guide == null || guide.isLoading) "Chargement…" else "Horaires indisponibles",
                                            color = TextPrimary, style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (width > 115.dp && cell.programme != null) {
                                        Text(
                                            programmeTimeRange(cell.programme), color = TextSecondary,
                                            style = MaterialTheme.typography.labelLarge, maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 42.dp),
            horizontalArrangement = Arrangement.spacedBy(15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val programme = selectedSlot.programme
            Text(
                listOfNotNull(catalogDisplayTitle(channel.name), programme?.title).joinToString("   ·   "),
                color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontSize = 19.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
                if (programme == null) "OK pour regarder la chaîne" else programmeTimeRange(programme) +
                    if (selectedSlot.contains(now)) "   ·   OK pour regarder" else "   ·   OK pour les détails",
                color = TextSecondary, style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )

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
    val scale by animateFloatAsState(
        if (focused) 1f else .97f,
        tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing),
        label = "Commande du guide",
    )
    Box(
        modifier.widthIn(min = 40.dp, max = 235.dp).heightIn(min = 38.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, indication = null, interactionSource = null, onClick = onClick)
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(1.dp, if (focused) FocusSurface.copy(alpha = .35f) else Color.Transparent)
            .padding(1.dp)
            .background(if (selected) AccentDeep else SurfaceLow)
            .border(1.dp, if (focused || selected) FocusSurface else OutlineGhost)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = foreground)
        else Text(label, modifier = Modifier.clearAndSetSemantics { }, color = foreground, style = MaterialTheme.typography.titleMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val GUIDE_STEP = 30 * 60_000L
private const val GUIDE_SPAN = 5 * GUIDE_STEP
