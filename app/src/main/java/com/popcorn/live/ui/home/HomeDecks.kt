package com.popcorn.live.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.profile.ProfileInitial
import com.popcorn.live.ui.startup.StartupTransition
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary

internal typealias TargetModifier = (HomeTarget) -> Modifier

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
    Row(modifier.then(startup?.navigation ?: Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) {
            PopcornBrand(Modifier.fillMaxHeight().width(146.dp).then(startup?.logoTarget ?: Modifier))
        }
        if (search != null) {
            HomeButton(target(HomeTarget.Search).height(40.dp).widthIn(max = 210.dp), searchShelf ?: search.open) {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Search, null, tint = TextPrimary)
                    Copy("Rechercher", 17)
                }
            }
        }
        Copy(programmeClockLabel(now), 17)
        HomeButton(target(HomeTarget.Settings).size(40.dp), onOpenSettings) {
            Icon(Icons.Rounded.Settings, "Paramètres", tint = TextPrimary)
        }
        if (profile != null) {
            val viewer = profile.profile
            val label = viewer?.name ?: "Profils"
            HomeButton(target(HomeTarget.Profile).size(40.dp).semantics { contentDescription = label }, profile.open) {
                if (viewer == null) Copy("P", 17)
                else ProfileInitial(viewer.name.first(), viewer.theme, Modifier.fillMaxSize().padding(4.dp))
            }
        }
    }
}

@Composable
internal fun ColumnScope.GuideDeck(
    channels: List<LiveChannel>,
    sources: Map<Int, List<LiveChannelVariant>>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    selected: State<HomeTarget>,
    videoReady: Boolean,
    startup: StartupTransition?,
    target: TargetModifier,
    play: (LiveChannel) -> Unit,
    onBrowse: () -> Unit,
) {
    val current = channels.firstOrNull()
    val programme = guides[current?.streamId]?.now(now)
    val title = current?.let { catalogDisplayTitle(it.name) }
    HomeButton(
        target(HomeTarget.Broadcast).fillMaxWidth().weight(1f).then(startup?.firstCard ?: Modifier),
        { if (current != null) play(current) else onBrowse() },
    ) { drift ->
        if (!videoReady) {
            if (programme?.backdropUrl.isNullOrBlank()) Box(Modifier.fillMaxSize().background(SurfaceHigh))
            else Artwork(programme.backdropUrl, drift = drift)
        }
        Column(Modifier.fillMaxSize()) {
            if (title != null) Row(
                Modifier.padding(8.dp).background(SurfaceLow).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).drawBehind { drawCircle(LiveRed) })
                Copy("DIRECT", 14)
                Box(Modifier.width(1.dp).height(18.dp).background(OutlineGhost))
                Copy(title, 15)
            }
            // Only the space between the badge and the measured title is available for the logo.
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                if (!videoReady && current != null && programme?.backdropUrl.isNullOrBlank()) {
                    ChannelLogo(
                        current.name, current.streamIcon, Modifier.fillMaxHeight().fillMaxWidth(.65f).graphicsLayer { scaleX = drift.value; scaleY = scaleX },
                        framed = false, sources = sources[current.streamId].orEmpty(),
                    )
                }
            }
            Column(Modifier.fillMaxWidth().background(SurfaceLow).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Copy(programme?.title ?: if (current == null) "Voir les chaînes" else "En direct", 18, lines = 2)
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
    if (channels.isNotEmpty()) {
        ProgrammeLine(channels, selected, guides, now)
        Row(Modifier.fillMaxWidth().height(LocalHomeLayout.current.stationsHeight), horizontalArrangement = Arrangement.spacedBy(HomeGap)) {
            channels.forEachIndexed { index, channel ->
                HomeButton(
                    target(stations[index]).weight(1f).fillMaxHeight(),
                    { play(channel) },
                ) { drift ->
                    Column(Modifier.fillMaxSize().background(SurfaceHigh)) {
                        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                            ChannelLogo(
                                channel.name, channel.streamIcon,
                                Modifier.fillMaxSize().padding(3.dp).graphicsLayer {
                                    scaleX = drift.value
                                    scaleY = scaleX
                                },
                                cornerRadius = 0.dp, framed = false, sources = sources[channel.streamId].orEmpty(),
                            )
                        }
                        Box(Modifier.fillMaxWidth().background(SurfaceLow).padding(horizontal = 5.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Copy(catalogDisplayTitle(channel.name), 14, weight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgrammeLine(
    channels: List<LiveChannel>,
    selected: State<HomeTarget>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
) {
    val current = channels.first()
    val hovered = channels.getOrNull(stations.indexOf(selected.value)) ?: channels.first()
    val guide = guides[hovered.streamId]
    val next = hovered == current
    val show = if (next) guide?.next(now) else guide?.now(now)
    Row(Modifier.fillMaxWidth().height(LocalHomeLayout.current.programmeHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Copy(if (show == null) catalogDisplayTitle(hovered.name) else if (next) "À suivre" else programmeTimeRange(show), 15, Modifier.widthIn(max = 140.dp), color = Accent)
        Copy(show?.title ?: "Programme indisponible", 15)
    }
}
