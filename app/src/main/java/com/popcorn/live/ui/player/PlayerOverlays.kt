package com.popcorn.live.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

/** Display-only EPG data, independent from the provider and its timestamps. */
data class PlayerProgramInfo(
    val title: String,
    val timeRange: String,
    val progress: Float? = null,
)

data class LiveCatalogueOffer(
    val item: MediaItem,
    val programme: LiveProgramme,
    val onOpenDetails: () -> Unit,
)

data class LiveChannelControls(
    val canChangeChannel: Boolean,
    val onPreviousChannel: () -> Unit,
    val onNextChannel: () -> Unit,
    val currentProgram: PlayerProgramInfo? = null,
    val nextProgram: PlayerProgramInfo? = null,
    val isLoadingPrograms: Boolean = false,
    val catalogueOffer: LiveCatalogueOffer? = null,
    val zapChannels: List<LiveZapChannel> = emptyList(),
    val currentStreamId: Int? = null,
    val onZapChannel: (Int) -> Unit = {},
    val onLoadProgrammeWindow: (List<Int>) -> Unit = {},
)

data class LiveZapChannel(
    val streamId: Int,
    val title: String,
    val logoUrl: String?,
    val programme: String? = null,
)

internal enum class LiveControlsFocus { Play, Previous, Next, Zapper }

@Composable
internal fun LivePlaybackOverlay(
    content: PlayerContent,
    controls: LiveChannelControls,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onBack: () -> Unit,
    onTrackSelection: (() -> Unit)? = null,
    onOpenZapper: (() -> Unit)? = null,
    playFocus: FocusRequester,
    modifier: Modifier = Modifier,
    initialFocus: LiveControlsFocus = LiveControlsFocus.Play,
) {
    val buttonSize = Modifier.size(width = 146.dp, height = 44.dp)
    val buttonText = MaterialTheme.typography.titleMedium
    val previousFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val zapperFocus = remember { FocusRequester() }
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(entrance) {
        entrance.animateTo(1f, tween(PopcornMotion.CONTROLS_MILLIS, easing = PopcornMotion.Easing))
    }
    LaunchedEffect(content.key) {
        withFrameNanos { }
        when (initialFocus) {
            LiveControlsFocus.Play -> playFocus
            LiveControlsFocus.Previous -> if (controls.canChangeChannel) previousFocus else playFocus
            LiveControlsFocus.Next -> if (controls.canChangeChannel) nextFocus else playFocus
            LiveControlsFocus.Zapper -> if (onOpenZapper != null) zapperFocus else playFocus
        }.requestFocus()
    }
    val animatedDecoration = Modifier.graphicsLayer {
        alpha = .74f + .26f * entrance.value
        translationY = PopcornMotion.CONTROLS_OFFSET_DP.dp.toPx() * (1f - entrance.value)
    }
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().then(animatedDecoration).background(
            Brush.verticalGradient(listOf(Color.Transparent, Obsidian.copy(alpha = 0.94f), Obsidian)),
        ))
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 36.dp, top = 44.dp, end = 36.dp, bottom = 24.dp),
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).then(animatedDecoration), verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(
                    name = content.title,
                    imageUrl = content.imageUrl,
                    modifier = Modifier.size(48.dp),
                    cornerRadius = 12.dp,
                    contentPadding = 5.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("● En direct", color = LiveRed, style = MaterialTheme.typography.labelLarge)
                    Text(
                        catalogDisplayTitle(content.title),
                        color = TextPrimary,
                        style = MaterialTheme.typography.headlineLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TvActionButton("Retour", onBack, buttonSize, textStyle = buttonText)
        }
        Row(modifier = animatedDecoration, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val current = controls.currentProgram
                Text(
                    current?.let { "Maintenant · ${it.timeRange}" } ?: "Maintenant",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    current?.title ?: if (controls.isLoadingPrograms) {
                        "Chargement du programme…"
                    } else {
                        "Programme non renseigné"
                    },
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                current?.progress?.takeIf(Float::isFinite)?.let { progress ->
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = Accent,
                        trackColor = TextSecondary.copy(alpha = 0.25f),
                    )
                }
            }
            controls.nextProgram?.let { next ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "À suivre · ${next.timeRange}",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        next.title,
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val actionSize = Modifier.weight(1f).height(44.dp)
            if (controls.canChangeChannel) {
                TvActionButton("‹ Précédente", controls.onPreviousChannel, actionSize.focusRequester(previousFocus), textStyle = buttonText)
            }
            TvActionButton(
                label = if (isPlaying) "Pause" else "Reprendre",
                onClick = onTogglePlay,
                primary = true,
                modifier = actionSize.focusRequester(playFocus),
                textStyle = buttonText,
            )
            if (controls.canChangeChannel) {
                TvActionButton("Suivante ›", controls.onNextChannel, actionSize.focusRequester(nextFocus), textStyle = buttonText)
            }
            if (onOpenZapper != null) {
                TvActionButton("Zapper", onOpenZapper, actionSize.focusRequester(zapperFocus), textStyle = buttonText)
            }
            if (onTrackSelection != null) {
                TvActionButton("Audio et sous-titres", onTrackSelection, actionSize, textStyle = buttonText)
            }
        }
        Text(
            if (controls.canChangeChannel) "↑ ↓  Zapper     OK  Commandes" else "OK  Commandes",
            color = TextSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
        }
    }
}

@Composable
internal fun LiveZapper(
    controls: LiveChannelControls,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeIndex = controls.zapChannels.indexOfFirst { it.streamId == controls.currentStreamId }.coerceAtLeast(0)
    val activeId = controls.zapChannels.getOrNull(activeIndex)?.streamId
    val list = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex)
    val activeFocus = remember { FocusRequester() }
    val loadWindow = rememberUpdatedState(controls.onLoadProgrammeWindow)
    LaunchedEffect(activeId) {
        if (activeId == null) return@LaunchedEffect
        list.scrollToItem(activeIndex)
        withFrameNanos { }
        activeFocus.requestFocus()
    }
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int } }.collect { ids ->
            if (ids.isNotEmpty()) loadWindow.value(ids)
        }
    }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier.widthIn(max = 500.dp).padding(28.dp)
            .background(SurfaceLow, shape).border(1.dp, OutlineGhost, shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Zapper", Modifier.weight(1f), color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
            TvActionButton("Commandes", onClose)
        }
        LazyColumn(
            state = list,
            modifier = Modifier.heightIn(max = 342.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(controls.zapChannels, key = { it.streamId }) { channel ->
                val active = channel.streamId == controls.currentStreamId
                var focused by remember { mutableStateOf(false) }
                val rowShape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .then(if (channel.streamId == activeId) Modifier.focusRequester(activeFocus) else Modifier)
                        .onFocusChanged { focused = it.hasFocus }
                        .clip(rowShape)
                        .background(if (focused || active) SurfaceHighest else SurfaceHigh)
                        .border(1.5.dp, if (focused) FocusSurface else Color.Transparent, rowShape)
                        .clickable(role = Role.Button) { if (!active) controls.onZapChannel(channel.streamId) }
                        .semantics { selected = active }
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChannelLogo(channel.title, channel.logoUrl, modifier = Modifier.size(39.dp), contentPadding = 3.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(catalogDisplayTitle(channel.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        channel.programme?.let { Text(it, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (active) Text("À l’écran", color = Accent, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun LiveCatalogueSuggestion(
    offer: LiveCatalogueOffer,
    buttonModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val item = offer.item
    val title = catalogDisplayTitle(item.name)
    val shape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .background(Obsidian, shape)
            .border(1.dp, OutlineGhost, shape)
            .padding(14.dp),
    ) {
        ChannelLogo(
            name = title,
            imageUrl = item.posterUrl,
            modifier = Modifier.size(width = 64.dp, height = 96.dp),
            cornerRadius = 8.dp,
            contentPadding = 0.dp,
            framed = false,
            contentScale = ContentScale.Crop,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (item.kind == MediaKind.Movies) "Film au catalogue" else "Série au catalogue",
                color = Accent,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TvActionButton(
                label = "Voir la fiche",
                onClick = offer.onOpenDetails,
                modifier = buttonModifier,
                primary = true,
                description = "Voir la fiche de $title",
                textStyle = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
internal fun PlaybackLoadingOverlay() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .background(Obsidian.copy(alpha = 0.85f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .padding(20.dp),
        ) {
            CircularProgressIndicator(Modifier.size(28.dp), color = Accent, strokeWidth = 3.dp)
            Text("Chargement de la vidéo…", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun PlaybackFailureOverlay(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onNextChannel: (() -> Unit)? = null,
) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        retryFocus.requestFocus()
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(Obsidian.copy(alpha = 0.97f))
            .padding(40.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Text("La lecture s’est interrompue", color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
        Text(message, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TvActionButton("Réessayer", onRetry, Modifier.focusRequester(retryFocus), primary = true)
            onNextChannel?.let { TvActionButton("Chaîne suivante", it) }
            TvActionButton("Retour", onBack)
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
internal fun PlayerTitleOverlay(
    content: PlayerContent,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(Obsidian.copy(alpha = 0.86f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(content.label, color = Accent, style = MaterialTheme.typography.labelLarge)
            Text(
                content.title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
