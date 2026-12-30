package com.popcorn.live.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.profile.ProfileInitial
import com.popcorn.live.ui.startup.StartupTransition
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextSecondary

internal typealias TargetModifier = (HomeTarget) -> Modifier
internal val StationRowHeight = 90.5.dp

@Composable
internal fun HomeHeader(
    now: Long,
    startup: StartupTransition?,
    target: TargetModifier,
    onOpenSettings: () -> Unit,
    searchShelf: (() -> Unit)?,
    modifier: Modifier,
) {
    val profile = LocalCatalogProfile.current
    val search = LocalCatalogSearch.current
    Row(modifier.then(startup?.navigation ?: Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.weight(1f)) {
            PopcornBrand(Modifier.fillMaxHeight().width(168.dp).then(startup?.logoTarget ?: Modifier))
        }
        if (search != null) {
            HomeButton(target(HomeTarget.Search).fillMaxHeight().width(184.dp), searchShelf ?: search.open) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Search, null, tint = Color.White)
                    Copy("Rechercher", 18)
                }
            }
        }
        Copy(programmeClockLabel(now), 21)
        HomeButton(target(HomeTarget.Settings).size(44.dp), onOpenSettings) {
            Icon(Icons.Rounded.Settings, "Paramètres", tint = Color.White)
        }
        if (profile != null) {
            val viewer = profile.profile
            val label = viewer?.name ?: "Profils"
            HomeButton(target(HomeTarget.Profile).size(44.dp).semantics { contentDescription = label }, profile.open) {
                if (viewer == null) Copy("P", 19)
                else ProfileInitial(viewer.name.first(), viewer.theme, Modifier.fillMaxSize().padding(4.dp))
            }
        }
    }
}

@Composable
internal fun ColumnScope.GuideDeck(
    current: LiveChannel?,
    shortcuts: List<HomeStation>,
    images: HomeImages,
    guideFor: (Int) -> LiveProgrammeGuide?,
    now: Long,
    selected: State<HomeTarget>,
    videoReady: Boolean,
    pulse: Boolean,
    startup: StartupTransition?,
    target: TargetModifier,
    play: (LiveChannel) -> Unit,
    onBrowse: () -> Unit,
) {
    val programme = current?.let { guideFor(it.streamId) }?.now(now)
    val title = current?.let { catalogDisplayTitle(it.name) }
    val backdrop = images.available(programme?.backdropUrl)
    val logo = shortcuts.firstOrNull { it.channel.streamId == current?.streamId }?.logo
    HomeButton(
        target(HomeTarget.Broadcast).fillMaxWidth().weight(1f).then(startup?.firstCard ?: Modifier),
        { if (current != null) play(current) else onBrowse() },
        zoom = 1.046f,
    ) { drift ->
        if (videoReady) Box(Modifier.fillMaxSize().background(Shade))
        PreviewFallback(videoReady) { Artwork(backdrop, drift = drift, images = images) }
        Column(Modifier.fillMaxSize()) {
            if (title != null) Row(
                Modifier.padding(10.dp).background(Color.Black.copy(.7f)).padding(7.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveBeacon(pulse)
                Copy("DIRECT", 14)
                Box(Modifier.width(1.dp).height(18.dp).background(Color.White.copy(.45f)))
                Copy(title, 16)
            }
            // Only the space between the badge and the measured title is available for the logo.
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (backdrop == null && logo != null) PreviewFallback(videoReady) {
                    AsyncImage(logo, null, Modifier.fillMaxHeight().fillMaxWidth(.65f),
                        contentScale = ContentScale.Fit, onError = { images.reject(logo) })
                }
            }
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Copy(programme?.title ?: if (current == null) "Voir les chaînes" else "En direct", 32, lines = 2)
                if (programme != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Copy(programmeClockLabel(programme.startAtMillis), 14)
                        ProgressLine(programme.progressAt(now), Modifier.weight(1f))
                        Copy(programmeClockLabel(programme.endAtMillis), 14)
                    }
                }
            }
        }
    }
    if (current != null) ProgrammeLine(current, shortcuts, selected, guideFor, now)
    if (shortcuts.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().height(StationRowHeight), horizontalArrangement = Arrangement.spacedBy(HomeGap)) {
            shortcuts.forEachIndexed { index, (channel, icon) ->
                HomeButton(
                    target(stations[index]).weight(1f).fillMaxHeight(),
                    { play(channel) }, zoom = 1.104f, pivot = BottomCenter,
                ) {
                    AsyncImage(
                        icon, catalogDisplayTitle(channel.name),
                        Modifier.fillMaxSize().background(TileBase).padding(6.dp),
                        placeholder = images.placeholder, error = images.placeholder,
                        onError = { images.reject(icon) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewFallback(videoReady: Boolean, content: @Composable () -> Unit) {
    if (reducedHomeMotion()) {
        if (!videoReady) content()
        return
    }
    AnimatedVisibility(
        visible = !videoReady,
        enter = EnterTransition.None,
        exit = fadeOut(tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing)),
    ) { content() }
}

@Composable
private fun ProgrammeLine(
    current: LiveChannel,
    shortcuts: List<HomeStation>,
    selected: State<HomeTarget>,
    guideFor: (Int) -> LiveProgrammeGuide?,
    now: Long,
) {
    val hovered = shortcuts.getOrNull(stations.indexOf(selected.value))?.channel ?: current
    val guide = guideFor(hovered.streamId)
    val next = hovered.streamId == current.streamId
    val show = if (next) guide?.next(now) else guide?.now(now)
    Row(Modifier.fillMaxWidth().height(51.2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Copy(if (show == null) catalogDisplayTitle(hovered.name) else if (next) "À suivre" else programmeTimeRange(show), 15, color = Honey)
        Copy(show?.title ?: "Programme indisponible", 18)
    }
}

@Composable
private fun LiveBeacon(enabled: Boolean) {
    val wave = remember { mutableFloatStateOf(0f) }
    val animate = enabled && !reducedHomeMotion()
    LaunchedEffect(animate) {
        wave.floatValue = 0f
        var tick = 0
        // Ten small steps per half-cycle. Do not keep a frame callback running on an idle TV.
        while (animate && isActive) {
            delay(130)
            tick = (tick + 1) % 20
            val progress = if (tick <= 10) tick / 10f else (20 - tick) / 10f
            wave.floatValue = FastOutSlowInEasing.transform(progress)
        }
    }
    Box(Modifier.size(15.dp).graphicsLayer { }.drawBehind {
        val t = wave.floatValue
        drawCircle(LiveRed.copy(alpha = .16f + .07f * t), (4.4f + 4.5f * t).dp.toPx())
        drawCircle(LiveRed, 3.8.dp.toPx())
    })
}
