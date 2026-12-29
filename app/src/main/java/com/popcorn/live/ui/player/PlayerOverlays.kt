package com.popcorn.live.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.sourceLabels
import com.popcorn.live.ui.live.LiveFavoriteColor
import com.popcorn.live.ui.live.favoriteActionLabel
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

/** Display-only EPG data, independent from the provider and its timestamps. */
data class PlayerProgramInfo(
    val title: String,
    val timeRange: String,
    val progress: Float? = null,
    val backdropUrl: String? = null,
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
    val sources: List<LiveChannelVariant> = emptyList(),
    val onSourceSelected: (LiveChannel) -> Unit = {},
    val isFavorite: Boolean = false,
    val onFavoriteToggled: (() -> Unit)? = null,
    val onSearch: (() -> Unit)? = null,
)

data class LiveZapChannel(
    val streamId: Int,
    val title: String,
    val logoUrl: String?,
    val programme: String? = null,
)

internal enum class PlayerControlsFocus { Play, Previous, Next, Zapper, Source, Tracks, Favorite }

@Composable
internal fun PlayerLayer(
    visible: Boolean,
    modifier: Modifier = Modifier,
    edge: Int = 0,
    content: @Composable () -> Unit,
) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    if (reduced) {
        if (visible) Box(modifier) { content() }
        return
    }
    val duration = if (edge == 0) PopcornMotion.CONTROLS_MILLIS else PopcornMotion.CONTEXT_MILLIS
    val fade = tween<Float>(duration, easing = PopcornMotion.Easing)
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    AnimatedVisibility(
        visibleState = state,
        modifier = modifier,
        enter = if (edge == 0) fadeIn(fade) else fadeIn(fade) +
            slideInHorizontally(tween(duration, easing = PopcornMotion.Easing)) { edge * it / 25 },
        exit = fadeOut(fade),
    ) { content() }
}

internal val PlayerFadeHeight = 104.dp

internal fun Modifier.playerScrim() = fillMaxWidth()
    .background(Brush.verticalGradient(0f to Color.Transparent, .44f to Obsidian.copy(alpha = .78f), 1f to Obsidian))
    .padding(horizontal = 62.dp).padding(top = PlayerFadeHeight, bottom = 42.dp)

@Composable
internal fun PlayerHeading(label: String, title: String) {
    Column {
        Text(label, color = TextSecondary, style = MaterialTheme.typography.titleLarge, fontSize = 18.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title, color = TextPrimary, style = MaterialTheme.typography.displayMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun PlayerShortcutGuide(isLive: Boolean, canZap: Boolean, canFavorite: Boolean) {
    Row(
        Modifier.playerScrim(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canZap) {
            PlayerShortcut("↑", "Chaîne précédente")
            PlayerShortcut("↓", "Chaîne suivante")
        }
        if (isLive) {
            PlayerShortcut("← →", "Ouvrir le menu")
            if (canFavorite) PlayerShortcut("Maintenir OK", "Favoris")
        } else {
            PlayerShortcut("↑ ↓ ← →", "Ouvrir le menu")
            PlayerShortcut("OK", "Lecture / pause")
        }
        PlayerShortcut("Retour", "Quitter le lecteur")
    }
}

@Composable
private fun PlayerShortcut(key: String, description: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(key, color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1,
            modifier = Modifier.background(SurfaceHigh).padding(horizontal = 6.dp, vertical = 4.dp))
        Text(description, color = TextSecondary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
internal fun LivePlaybackOverlay(
    content: PlayerContent,
    controls: LiveChannelControls,
    isPlaying: Boolean,
    canPause: Boolean,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onTrackSelection: (() -> Unit)?,
    onOpenZapper: (() -> Unit)?,
    onOpenSources: (() -> Unit)?,
    playFocus: FocusRequester,
    initialFocus: PlayerControlsFocus,
    showOffer: Boolean,
    onOfferFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val previousFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val sourceFocus = remember { FocusRequester() }
    val tracksFocus = remember { FocusRequester() }
    val favoriteFocus = remember { FocusRequester() }
    val sourceLabel = remember(controls.sources, controls.currentStreamId) {
        val index = controls.sources.indexOfFirst { it.channel.streamId == controls.currentStreamId }
        controls.sources.sourceLabels().getOrNull(index)
    }
    LaunchedEffect(content.key) {
        when (initialFocus) {
            PlayerControlsFocus.Play, PlayerControlsFocus.Zapper -> playFocus
            PlayerControlsFocus.Previous -> if (controls.canChangeChannel) previousFocus else playFocus
            PlayerControlsFocus.Next -> if (controls.canChangeChannel) nextFocus else playFocus
            PlayerControlsFocus.Source -> if (onOpenSources != null) sourceFocus else playFocus
            PlayerControlsFocus.Tracks -> if (onTrackSelection != null) tracksFocus else playFocus
            PlayerControlsFocus.Favorite -> if (controls.onFavoriteToggled != null) favoriteFocus else playFocus
        }.requestFocus()
    }
    val current = controls.currentProgram
    Column(modifier.playerScrim(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(30.dp)) {
            Column(Modifier.weight(1.6f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("● En direct", color = LiveRed, style = MaterialTheme.typography.titleLarge)
                    Text(
                        listOfNotNull(catalogDisplayTitle(content.title), sourceLabel, current?.timeRange).joinToString("  ·  "),
                        color = TextSecondary, style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    current?.title ?: if (controls.isLoadingPrograms) "Chargement du programme…" else "Programme non renseigné",
                    color = TextPrimary, style = MaterialTheme.typography.displayMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            controls.nextProgram?.let { next ->
                Column(Modifier.weight(1f)) {
                    Text("À suivre  ·  ${next.timeRange}", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
                    Text(next.title, color = TextPrimary, style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        current?.progress?.takeIf { it in 0f..1f }?.let { progress ->
            Box(Modifier.fillMaxWidth().height(2.5.dp).background(TextPrimary.copy(alpha = .42f))) {
                Spacer(Modifier.fillMaxWidth(progress).fillMaxHeight().background(CinemaFocus))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            controls.onFavoriteToggled?.let { toggle ->
                PlayerCommand(favoriteActionLabel(controls.isFavorite), toggle, Modifier.focusRequester(favoriteFocus)) { tint ->
                    Text(
                        if (controls.isFavorite) "★" else "☆",
                        color = if (controls.isFavorite) LiveFavoriteColor else tint,
                        fontSize = 25.sp,
                    )
                }
            }
            if (controls.canChangeChannel) {
                PlayerCommand("Chaîne précédente", controls.onPreviousChannel, Modifier.focusRequester(previousFocus)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, Modifier.size(24.dp), tint = it)
                }
            }
            if (onOpenZapper != null) {
                PlayerCommand("Zapper", onOpenZapper, Modifier.focusRequester(playFocus), showText = true) {
                    Icon(Icons.AutoMirrored.Rounded.List, null, Modifier.size(22.dp), tint = it)
                }
            }
            if (controls.canChangeChannel) {
                PlayerCommand("Chaîne suivante", controls.onNextChannel, Modifier.focusRequester(nextFocus)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(24.dp), tint = it)
                }
            }
            if (canPause) {
                PlayCommand(isPlaying, false, onTogglePlay, if (onOpenZapper == null) Modifier.focusRequester(playFocus) else Modifier)
            }
            if (!canPause && onOpenZapper == null) {
                PlayerCommand("Retour", onBack, Modifier.focusRequester(playFocus), showText = true) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(22.dp), tint = it)
                }
            }
            if (onOpenSources != null) {
                PlayerCommand("Sources", onOpenSources, Modifier.focusRequester(sourceFocus), showText = true) {
                    Icon(Icons.Rounded.Settings, null, Modifier.size(21.dp), tint = it)
                }
            }
            if (showOffer && controls.catalogueOffer != null) {
                PlayerCommand("Voir la fiche", controls.catalogueOffer.onOpenDetails,
                    Modifier.onFocusChanged { onOfferFocusChanged(it.hasFocus) }, showText = true) {
                    Icon(Icons.Rounded.Info, null, Modifier.size(21.dp), tint = it)
                }
            }
            Spacer(Modifier.weight(1f))
            controls.onSearch?.let { search ->
                PlayerCommand("Rechercher", search) { Icon(Icons.Rounded.Search, null, Modifier.size(23.dp), tint = it) }
            }
            if (onTrackSelection != null) TracksCommand(onTrackSelection, Modifier.focusRequester(tracksFocus))
        }
    }
}

internal const val PANEL_WIDTH = .4f

internal fun Modifier.playerPanel(left: Boolean): Modifier {
    val shade = Obsidian.copy(alpha = .88f)
    val gradient = if (left) {
        Brush.horizontalGradient(0f to Obsidian, .66f to shade, 1f to Color.Transparent)
    } else {
        Brush.horizontalGradient(0f to Color.Transparent, .34f to shade, 1f to Obsidian)
    }
    return fillMaxWidth(.56f).fillMaxHeight().background(gradient)
        .padding(vertical = 48.dp, horizontal = 56.dp)
}

@Composable
internal fun LiveSourceSelection(
    controls: LiveChannelControls,
    confirmedStreamId: Int?,
    onClose: () -> Unit,
) {
    val labels = remember(controls.sources) { controls.sources.sourceLabels() }
    val focusIndex = remember {
        controls.sources.indexOfFirst { it.channel.streamId == confirmedStreamId }.coerceAtLeast(0)
    }
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = focusIndex)
    Column(Modifier.playerPanel(left = false), horizontalAlignment = Alignment.End) {
        Column(Modifier.fillMaxWidth(.69f)) {
            TrackHeading("SOURCES")
            LazyColumn(state = list) {
                itemsIndexed(controls.sources, key = { _, source -> source.channel.streamId }) { index, source ->
                    TrackRow(
                        labels[index], source.channel.streamId == confirmedStreamId,
                        if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
                    ) {
                        onClose()
                        if (source.channel.streamId != controls.currentStreamId) controls.onSourceSelected(source.channel)
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        list.scrollToItem(focusIndex)
        focus.requestFocus()
    }
}

@Composable
internal fun LiveZapper(
    controls: LiveChannelControls,
    confirmedStreamId: Int?,
    onClose: () -> Unit,
) {
    val initialIndex = remember { controls.zapChannels.indexOfFirst { it.streamId == controls.currentStreamId }.coerceAtLeast(0) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val activeFocus = remember { FocusRequester() }
    val loadWindow = rememberUpdatedState(controls.onLoadProgrammeWindow)
    LaunchedEffect(Unit) {
        list.scrollToItem(initialIndex)
        activeFocus.requestFocus()
    }
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int } }.collect { ids ->
            if (ids.isNotEmpty()) loadWindow.value(ids)
        }
    }
    Column(Modifier.playerPanel(left = false), horizontalAlignment = Alignment.End) {
        Column(Modifier.fillMaxWidth(.69f)) {
            TrackHeading("ZAPPER")
            LazyColumn(state = list) {
                itemsIndexed(controls.zapChannels, key = { _, channel -> channel.streamId }) { index, channel ->
                    TrackRow(
                        catalogDisplayTitle(channel.title), channel.streamId == confirmedStreamId,
                        if (index == initialIndex) Modifier.focusRequester(activeFocus) else Modifier,
                        channel = channel,
                    ) {
                        if (channel.streamId == controls.currentStreamId) onClose() else controls.onZapChannel(channel.streamId)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaybackFailureOverlay(
    context: String,
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onNextChannel: (() -> Unit)? = null,
    onOpenSources: (() -> Unit)? = null,
) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { retryFocus.requestFocus() }
    Column(Modifier.playerScrim(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PlayerHeading(context, message)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            PlayerCommand("Réessayer", onRetry, Modifier.focusRequester(retryFocus), showText = true) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(22.dp), tint = it)
            }
            if (onOpenSources != null) {
                PlayerCommand("Sources", onOpenSources, showText = true) {
                    Icon(Icons.Rounded.Settings, null, Modifier.size(22.dp), tint = it)
                }
            }
            if (onNextChannel != null) {
                PlayerCommand("Chaîne suivante", onNextChannel, showText = true) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = it)
                }
            }
            PlayerCommand("Retour", onBack, showText = true) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(22.dp), tint = it)
            }
        }
    }
}
