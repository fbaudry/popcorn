package com.popcorn.live.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.AccentDeep
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    channels: List<LiveChannel>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    entryIndex: Int,
    activeTab: FocusRequester,
    todayFocus: FocusRequester,
    requestEntryFocus: Boolean,
    onFocusRestored: () -> Unit,
    onLoadWindow: (List<Int>) -> Unit,
    onChannelSelected: (LiveChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (entryIndex - 2).coerceAtLeast(0))
    val rowFocus = remember { FocusRequester() }
    var returnToRow by remember { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableIntStateOf(channels[entryIndex].streamId) }
    var selectedIndex by rememberSaveable { mutableIntStateOf(entryIndex) }
    var selectedTime by rememberSaveable { mutableStateOf<Long?>(null) }
    var details by remember { mutableStateOf<Pair<LiveGuideAnchor, LiveProgramme>?>(null) }
    val row = channels.liveRowIndex(selectedId, selectedIndex)
    val channel = channels[row]
    val at = selectedTime ?: now
    val start = at / GUIDE_STEP * GUIDE_STEP - GUIDE_STEP
    val end = start + GUIDE_SPAN
    val loadWindow by rememberUpdatedState(onLoadWindow)
    LaunchedEffect(list, now / 60_000L) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int } }.collect { ids ->
            if (ids.isNotEmpty()) loadWindow(ids)
        }
    }
    RestoreLiveRow(list, channel.streamId.takeIf { requestEntryFocus || returnToRow }, row, rowFocus) {
        returnToRow = false
        onFocusRestored()
    }
    val selectedSlot = liveGuideSlots(guides[channel.streamId]?.programmes.orEmpty(), start, end).first { it.contains(at) }
    val headerWidth = 186.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Guide TV", Modifier.weight(1f), style = MaterialTheme.typography.displayMedium, color = TextPrimary)
            val day = remember(start) {
                SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(Date(at)).replaceFirstChar { it.titlecase(Locale.FRANCE) }
            }
            Text(day, color = TextSecondary, style = MaterialTheme.typography.titleLarge)
            TvActionButton(
                "Maintenant",
                {
                    selectedTime = null
                    returnToRow = true
                },
                Modifier.focusRequester(todayFocus).focusProperties {
                    up = activeTab
                    down = rowFocus
                },
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(headerWidth))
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
                    // The row owns focus so that incoming EPG cells never replace the focus target.
                    Row(
                        Modifier.fillMaxWidth().height(rowHeight)
                            .then(if (index == row) Modifier.focusRequester(rowFocus) else Modifier)
                            .focusProperties { if (index == 0) up = todayFocus }
                            .onFocusChanged {
                                focused = it.isFocused
                                if (focused) {
                                    selectedId = item.streamId
                                    selectedIndex = index
                                }
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val direction = when (event.key) {
                                    Key.DirectionLeft -> -1
                                    Key.DirectionRight -> 1
                                    else -> return@onPreviewKeyEvent false
                                }
                                val time = adjacentGuideTime(guide?.programmes.orEmpty(), selectedTime ?: now, now, direction)
                                selectedTime = time.takeUnless { it == now }
                                true
                            }
                            .clickable(role = Role.Button, onClickLabel = if (playable) "Regarder la chaîne" else "Détails") {
                                // OK can follow a horizontal move before Compose has redrawn the row.
                                val target = selectedTime ?: now
                                selectedTime = target
                                val requested = guideDetailsAt(guide?.programmes.orEmpty(), target, now)
                                if (requested == null) onChannelSelected(item)
                                else details = LiveGuideAnchor(item.streamId, target) to requested
                            }
                            .semantics {
                                contentDescription = listOfNotNull(
                                    name, programme?.title ?: "Horaires indisponibles", programme?.let(::programmeTimeRange),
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
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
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
                                val shape = RoundedCornerShape(9.dp)
                                Column(
                                    Modifier.offset(x = left).width(width).fillMaxHeight().padding(end = 3.dp)
                                        .background(background, shape)
                                        .border(if (active) 2.5.dp else 1.dp, if (active) FocusSurface else OutlineGhost, shape)
                                        .padding(horizontal = 10.dp),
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
            selectedIndex = openingRow.coerceIn(0, channels.lastIndex)
            selectedId = channels[selectedIndex].streamId
            returnToRow = true
        }
    } else {
        val close = remember { FocusRequester() }
        val dismiss = {
            details = null
            selectedTime = anchor.atMillis
            returnToRow = true
        }
        Dialog(onDismissRequest = dismiss) {
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.width(420.dp)
                    .background(SurfaceLow, RoundedCornerShape(20.dp))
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
                    TvActionButton("Retour au guide", dismiss, Modifier.focusRequester(close))
                    TvActionButton("Voir le direct", {
                        details = null
                        onChannelSelected(detailChannel)
                    })
                }
            }
            LaunchedEffect(Unit) { close.requestFocus() }
        }
    }
}

private const val GUIDE_STEP = 30 * 60_000L
private const val GUIDE_SPAN = 5 * GUIDE_STEP
