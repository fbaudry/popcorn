package com.popcorn.live.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.sports.SportsPhase
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.flow.first

@Composable
internal fun SportsPosters(
    posters: List<SportsPoster>,
    focusRequester: FocusRequester,
    restorePosterId: String?,
    onFocusRestored: () -> Unit,
    onChannelSelected: (String, LiveChannel) -> Unit,
) {
    val listState = rememberLazyListState()
    val restoreRequester = remember { FocusRequester() }
    val restoreIndex = posters.indexOfFirst { it.event.id == restorePosterId && it.channel != null }
    LaunchedEffect(restorePosterId, restoreIndex) {
        if (restoreIndex < 0) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        if (listState.layoutInfo.visibleItemsInfo.none { it.key == restorePosterId }) {
            listState.scrollToItem(restoreIndex)
            snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { visible ->
                visible.any { it.key == restorePosterId }
            }
        }
        repeat(4) {
            withFrameNanos { }
            if (runCatching { restoreRequester.requestFocus() }.getOrDefault(false)) {
                onFocusRestored()
                return@LaunchedEffect
            }
        }
    }
    val firstPlayableId = posters.firstOrNull { it.channel != null }?.event?.id
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Sport à la une", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        LazyRow(
            Modifier.fillMaxWidth(),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(posters, key = { it.event.id }) { poster ->
                val focusModifier = if (poster.event.id == firstPlayableId) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
                SportsPosterCard(
                    poster,
                    { channel -> onChannelSelected(poster.event.id, channel) },
                    if (poster.event.id == restorePosterId) {
                        focusModifier.focusRequester(restoreRequester)
                    } else {
                        focusModifier
                    },
                )
            }
        }
    }
}

@Composable
private fun SportsPosterCard(
    poster: SportsPoster,
    onChannelSelected: (LiveChannel) -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val channel = poster.channel
    val interactionSource = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val badge = when (poster.phase) {
        SportsPhase.Upcoming -> "À venir"
        SportsPhase.Live -> "En direct"
        SportsPhase.Scheduled -> null
    }
    Box(
        modifier.width(288.dp)
            .height(156.dp)
            .clip(shape)
            .background(SurfaceHigh)
            .border(2.dp, if (focused) Color(0xFFD7C7FF) else Color.Transparent, shape)
            .onFocusChanged { focused = it.hasFocus }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = channel != null,
                onClickLabel = "Regarder",
                role = Role.Button,
            ) {
                channel?.let(onChannelSelected)
            }
            .focusable(enabled = channel != null, interactionSource = interactionSource),
    ) {
        val artwork = poster.event.imageUrl
        if (artwork != null) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (poster.event.crests.size == 2) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                poster.event.crests.forEach { crest ->
                    AsyncImage(model = crest, contentDescription = null, modifier = Modifier.size(55.dp))
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Obsidian.copy(alpha = 0.52f),
                    0.32f to Color.Transparent,
                    0.66f to Obsidian.copy(alpha = 0.68f),
                    1f to Obsidian,
                ),
            ),
        )
        if (badge != null) {
            Text(
                badge,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    .background(Obsidian.copy(alpha = 0.87f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                color = if (poster.phase == SportsPhase.Live) LiveRed else TextPrimary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Column(
            Modifier.align(Alignment.BottomStart).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(poster.event.subtitle, color = TextSecondary, style = MaterialTheme.typography.labelLarge)
            Text(
                poster.event.title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val network = poster.event.network
            val channelLabel = when {
                network == null -> "Chaîne non confirmée"
                channel == null -> "$network · indisponible dans Popcorn"
                else -> network
            }
            Text(channelLabel, color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
