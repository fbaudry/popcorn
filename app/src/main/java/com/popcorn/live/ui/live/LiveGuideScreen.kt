package com.popcorn.live.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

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

@Composable
internal fun LiveGuideScreen(
    channels: List<LiveChannel>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    restoreAnchor: LiveGuideAnchor?,
    requestEntryFocus: Boolean,
    onFocusRestored: () -> Unit,
    onLoadWindow: (List<Int>) -> Unit,
    onChannelSelected: (LiveChannel, Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val windowStart = rememberSaveable { mutableLongStateOf(now / GUIDE_STEP * GUIDE_STEP) }
    LaunchedEffect(now) {
        if (now !in windowStart.longValue until windowStart.longValue + GUIDE_SPAN) {
            windowStart.longValue = now / GUIDE_STEP * GUIDE_STEP
        }
    }
    val start = windowStart.longValue
    val end = start + GUIDE_SPAN
    val list = rememberLazyListState()
    val requesters = remember { mutableMapOf<LiveGuideAnchor, FocusRequester>() }
    var selected by remember { mutableStateOf<LiveGuideAnchor?>(null) }
    var target by remember { mutableStateOf<LiveGuideAnchor?>(null) }
    val loadWindow by rememberUpdatedState(onLoadWindow)
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { item -> item.key as? Int } }.collect { ids ->
            if (ids.isNotEmpty()) loadWindow(ids)
        }
    }
    LaunchedEffect(requestEntryFocus, restoreAnchor, channels.isNotEmpty()) {
        if (requestEntryFocus && channels.isNotEmpty()) {
            target = restoreAnchor?.takeIf { anchor -> channels.any { it.streamId == anchor.streamId } }
                ?: LiveGuideAnchor(channels.first().streamId, now)
        }
    }
    LaunchedEffect(target) {
        val anchor = target ?: return@LaunchedEffect
        val row = channels.indexOfFirst { it.streamId == anchor.streamId }
        if (row < 0) return@LaunchedEffect
        if (list.layoutInfo.visibleItemsInfo.none { it.key == anchor.streamId }) list.scrollToItem(row)
        repeat(4) {
            withFrameNanos { }
            val slots = liveGuideSlots(guides[anchor.streamId]?.programmes.orEmpty(), start, end)
            val index = anchor.atMillis.coerceIn(start, end - 1)
            val slot = slots.firstOrNull { it.contains(index) }
            val requester = slot?.let { requesters[LiveGuideAnchor(anchor.streamId, it.start)] }
            if (requester?.requestFocus() == true) {
                if (requestEntryFocus) onFocusRestored()
                target = null
                return@LaunchedEffect
            }
        }
        target = null
    }
    val selectedChannel = channels.firstOrNull { it.streamId == selected?.streamId }
    val selectedSlot = selected?.let { anchor ->
        liveGuideSlots(guides[anchor.streamId]?.programmes.orEmpty(), start, end)
            .firstOrNull { it.contains(anchor.atMillis) }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(151.dp))
            repeat((GUIDE_SPAN / GUIDE_STEP).toInt()) { step ->
                Text(
                    programmeClockLabel(start + step * GUIDE_STEP),
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(channels, key = { it.streamId }) { channel ->
                val slots = remember(guides[channel.streamId]?.programmes, start, end) {
                    liveGuideSlots(guides[channel.streamId]?.programmes.orEmpty(), start, end)
                }
                Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.width(151.dp).padding(end = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelLogo(channel.name, channel.streamIcon, Modifier.size(44.dp), contentPadding = 3.dp)
                        Text(
                            catalogDisplayTitle(channel.name), color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val timelineWidth = maxWidth
                        slots.forEach { slot ->
                            key(slot.start) {
                                val cellKey = LiveGuideAnchor(channel.streamId, slot.start)
                                val requester = remember(cellKey) { FocusRequester() }
                                DisposableEffect(cellKey, requester) {
                                    requesters[cellKey] = requester
                                    onDispose { requesters.remove(cellKey) }
                                }
                                val left = timelineWidth * ((slot.start - start).toFloat() / GUIDE_SPAN)
                                val width = timelineWidth * ((slot.end - slot.start).toFloat() / GUIDE_SPAN)
                                val current = slot.contains(now)
                                val title = slot.programme?.title ?: "Horaires indisponibles"
                                val shape = RoundedCornerShape(6.dp)
                                var focused by remember { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier.offset(x = left).width(width).fillMaxHeight().padding(end = 3.dp)
                                        .focusRequester(requester)
                                        .onFocusChanged {
                                            focused = it.isFocused
                                            if (focused) {
                                                selected = target?.takeIf { it.streamId == channel.streamId }
                                                    ?: LiveGuideAnchor(channel.streamId, if (current) now else slot.start + (slot.end - slot.start) / 2)
                                            }
                                        }
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            val delta = when (event.key) {
                                                Key.DirectionUp -> -1
                                                Key.DirectionDown -> 1
                                                else -> return@onPreviewKeyEvent false
                                            }
                                            val base = target?.streamId ?: channel.streamId
                                            val index = channels.indexOfFirst { it.streamId == base } + delta
                                            val destination = channels.getOrNull(index) ?: return@onPreviewKeyEvent delta > 0
                                            target = LiveGuideAnchor(destination.streamId, selected?.atMillis ?: now)
                                            true
                                        }
                                        .background(if (focused) SurfaceHighest else if (current) SurfaceHigh else SurfaceLow, shape)
                                        .border(1.5.dp, if (focused) FocusSurface else if (current) Accent.copy(alpha = .52f) else OutlineGhost, shape)
                                        .clickable(role = Role.Button) {
                                            if (slot.programme == null || current) onChannelSelected(channel, selected?.atMillis ?: now)
                                        }
                                        .semantics { contentDescription = listOfNotNull(channel.name, title, slot.programme?.let(::programmeTimeRange)).joinToString(" · ") }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(title, color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 45.dp).background(Color.Black.copy(alpha = .24f), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val programme = selectedSlot?.programme
            Text(
                programme?.title ?: selectedChannel?.name?.let(::catalogDisplayTitle) ?: "Sélectionne un programme",
                color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selectedChannel != null) {
                Text(
                    if (programme == null) "OK · Regarder la chaîne" else
                        programmeTimeRange(programme) + if (selectedSlot?.contains(now) == true) " · OK · Regarder" else "",
                    color = TextSecondary, style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

private const val GUIDE_STEP = 30 * 60_000L
private const val GUIDE_SPAN = 5 * GUIDE_STEP
