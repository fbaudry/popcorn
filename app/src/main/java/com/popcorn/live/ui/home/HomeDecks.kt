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
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.popcorn.live.R
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.live.programmeTimeRange
import com.popcorn.live.ui.media.rememberLoadedMediaCard
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.profile.LocalCatalogProfile
import com.popcorn.live.ui.profile.ProfileInitial
import com.popcorn.live.ui.startup.StartupTransition
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.TextSecondary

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
    Row(modifier.then(startup?.navigation ?: Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.weight(1f)) {
            PopcornBrand(Modifier.fillMaxHeight().width(150.dp).then(startup?.logoTarget ?: Modifier))
        }
        if (search != null) {
            HomeButton(target(HomeTarget.Search).fillMaxHeight().width(165.dp), searchShelf ?: search.open) {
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
internal fun ColumnScope.DiscoveryDeck(
    ticket: HomeCard.Title?,
    revealed: Boolean,
    mood: Mood,
    matched: Boolean,
    target: TargetModifier,
    onTicket: () -> Unit,
    onChoose: () -> Unit,
    onSwap: () -> Unit,
) {
    val item = ticket?.item
    val detail = if (item != null) rememberLoadedMediaCard(item.kind, item.id, null).item else null
    val hint = detail?.plot?.trim()?.takeIf { it.isNotBlank() } ?: item?.genre?.takeIf { it.isNotBlank() }
    HomeButton(target(HomeTarget.Ticket).fillMaxWidth().weight(1f), onTicket) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (revealed) {
                    Artwork(ticket?.image)
                } else {
                    val artwork = when (mood) {
                        Mood.Escape -> R.drawable.startup_coast
                        Mood.Thrill -> R.drawable.startup_forest
                        Mood.Laugh, Mood.Feel -> R.drawable.startup_sunset
                        Mood.Any -> R.drawable.popcorn_startup_theater
                    }
                    AsyncImage(artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Color(0x67040912)).background(Shade))
                }
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Copy(if (revealed) item?.genre ?: "À découvrir" else "✦  Séance mystère", 16, color = Honey)
                    val lead = when {
                        ticket == null -> "Explorer les catalogues"
                        revealed -> ticket.title
                        !matched -> "Une autre envie ?"
                        else -> hint ?: "Un titre surprise à découvrir…"
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Copy(lead, if (lead.length > 65) 19 else 22, lines = 4)
                    }
                    if (ticket != null) Copy(ticket.caption, 15, color = TextSecondary)
                }
            }
            Box(Modifier.fillMaxWidth().height(46.dp).background(Gold), contentAlignment = Alignment.Center) {
                Copy(if (ticket == null) "Tout voir" else if (revealed) "Voir la fiche  →" else "Révéler le titre", 19, color = FocusText)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(49.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        HomeButton(target(HomeTarget.Mood).weight(1f).fillMaxHeight(), onChoose) {
            Copy(if (mood == Mood.Any) "Mon envie" else mood.label, 16)
        }
        HomeButton(target(HomeTarget.Shuffle).weight(1f).fillMaxHeight(), onSwap) { Copy("Autre idée", 16) }
    }
}

@Composable
internal fun ColumnScope.GuideDeck(
    channels: List<LiveChannel>,
    sources: Map<Int, List<LiveChannelVariant>>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    selected: HomeTarget,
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
        zoom = 1.03f,
    ) {
        Artwork(programme?.backdropUrl)
        if (current != null && programme?.backdropUrl.isNullOrBlank()) {
            ChannelLogo(
                current.name, current.streamIcon, Modifier.fillMaxHeight(.46f).fillMaxWidth(.65f),
                framed = false, sources = sources[current.streamId].orEmpty(),
            )
        }
        if (title != null) Row(
            Modifier.align(Alignment.TopStart).padding(10.dp).background(Color.Black.copy(.7f)).padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Copy("●", 13, color = LiveRed)
            Copy(title, 16)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Copy(programme?.title ?: if (current == null) "Voir les chaînes" else "En direct", 22, lines = 2)
            if (programme != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Copy(programmeClockLabel(programme.startAtMillis), 14)
                    ProgressLine(programme.progressAt(now), Modifier.weight(1f))
                    Copy(programmeClockLabel(programme.endAtMillis), 14)
                }
            }
        }
    }
    if (channels.isNotEmpty()) {
        val hovered = channels.getOrNull(stations.indexOf(selected)) ?: channels.first()
        val guide = guides[hovered.streamId]
        val next = hovered == current
        val show = if (next) guide?.next(now) else guide?.now(now)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Copy(if (show == null) catalogDisplayTitle(hovered.name) else if (next) "À suivre" else programmeTimeRange(show), 15, color = Honey)
            Copy(show?.title ?: "Programme indisponible", 16)
        }
        Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            channels.forEachIndexed { index, channel ->
                HomeButton(
                    target(stations[index]).weight(1f).fillMaxHeight(),
                    { play(channel) }, zoom = 1.06f,
                ) {
                    ChannelLogo(
                        channel.name, channel.streamIcon,
                        Modifier.fillMaxSize().background(TileBase).padding(6.dp),
                        cornerRadius = 0.dp, framed = false, sources = sources[channel.streamId].orEmpty(),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MoodPicker(pair: Boolean, onDismiss: () -> Unit, onPick: (Mood, Mood?) -> Unit) {
    var first by remember { mutableStateOf<Mood?>(null) }
    val start = remember { FocusRequester() }
    Dialog(onDismissRequest = { if (first != null) first = null else onDismiss() }) {
        LaunchedEffect(first) { start.requestFocus() }
        Column(Modifier.background(TileBase).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (pair) Copy(if (first == null) "À deux · 1 sur 2" else "À deux · 2 sur 2 · Passe la télécommande", 16, color = Honey)
            Copy(if (first == null) "De quoi as-tu envie ?" else "Et toi ?", 23)
            val choices = Mood.entries.filter { !pair || it != Mood.Any }
            choices.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { choice ->
                        HomeButton(
                            Modifier.weight(1f).height(57.dp).then(if (choice == choices.first()) Modifier.focusRequester(start) else Modifier),
                            {
                                if (pair && first == null) first = choice
                                else onPick(first ?: choice, choice.takeIf { pair })
                            },
                        ) { Copy(choice.label, 17) }
                    }
                }
            }
        }
    }
}
