package com.popcorn.live.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.R
import com.popcorn.live.ui.media.rememberLoadedMediaCard
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary

private val TicketShade = Brush.verticalGradient(
    0f to Obsidian.copy(.12f), .44f to Obsidian.copy(.60f), 1f to Obsidian,
)

private val Mood.artwork: Int get() = when (this) {
    Mood.Escape -> R.drawable.startup_coast
    Mood.Laugh -> R.drawable.startup_sunset
    Mood.Thrill -> R.drawable.startup_forest
    Mood.Short -> R.drawable.connection_cinema
    Mood.Feel, Mood.Any -> R.drawable.popcorn_startup_theater
}

@Composable
internal fun ColumnScope.DiscoveryDeck(
    ticket: HomeCard?,
    revealed: Boolean,
    mood: Mood,
    now: Long,
    target: TargetModifier,
    onTicket: () -> Unit,
    onChoose: () -> Unit,
    onSwap: () -> Unit,
) {
    val item = (ticket as? HomeCard.Title)?.item
    val detail = if (item != null) rememberLoadedMediaCard(item.kind, item.id, null).item else null
    val genre = (detail?.genre ?: item?.genre)?.takeIf(String::isNotBlank)
    val hint = (detail?.plot ?: item?.plot)?.trim()?.takeIf(String::isNotBlank)
    val copy = when {
        ticket == null && mood == Mood.Short -> "Aucun épisode de 30 min maxi avec une durée connue"
        ticket == null -> "Explorer les catalogues"
        revealed -> ticket.title
        item != null && mood != Mood.Short && !mood.matches(item) -> "Une autre envie ?"
        else -> hint ?: genre ?: "Un titre surprise à découvrir…"
    }
    val clue = when {
        mood != Mood.Any -> mood.label
        revealed -> genre ?: "À découvrir"
        else -> "Séance mystère"
    }
    val action = when {
        ticket == null -> "Tout voir"
        !revealed -> "Révéler le titre"
        ticket is HomeCard.Resume -> "Reprendre"
        else -> "Voir la fiche"
    }
    val reduced = reducedHomeMotion()
    val fade = homeTween()
    val cover = remember(ticket?.key, revealed, reduced) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(cover) { if (!reduced) cover.animateTo(1f, fade) }
    HomeButton(target(HomeTarget.Ticket).fillMaxWidth().weight(1f), onTicket) { drift ->
        Column(Modifier.fillMaxSize().background(TileBase)) {
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                val image = if (revealed) ticket?.image ?: mood.artwork else mood.artwork
                AsyncImage(image, null, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = drift.value
                    scaleY = scaleX
                    alpha = cover.value
                }, contentScale = ContentScale.Crop)
                Column(Modifier.fillMaxSize().background(TicketShade).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Copy("✦  $clue", 15, Modifier.background(SurfaceLow).padding(horizontal = 10.dp, vertical = 6.dp), Accent)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.BottomStart) {
                        Copy(copy, if (revealed) 22 else 17,
                            Modifier.graphicsLayer { alpha = cover.value }, lines = if (revealed) 2 else 4,
                        )
                    }
                    if (ticket != null) {
                        val (meta, end) = remember(ticket, now) { ticket.ticketTiming(now) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Copy(meta, 15, Modifier.weight(1f))
                            if (end != null) Copy(end, 15, color = Accent)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(40.dp).background(Accent),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            ) {
                if (revealed) Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = FocusText)
                Copy(action, 16, color = FocusText)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(HomeGap)) {
        TurnButton(if (mood == Mood.Any) "Mon envie" else mood.label,
            target(HomeTarget.Mood).weight(1f).fillMaxHeight(), onChoose)
        TurnButton("Autre idée", target(HomeTarget.Shuffle).weight(1f).fillMaxHeight(), onSwap, shuffle = true)
    }
}

@Composable
private fun TurnButton(label: String, modifier: Modifier, onClick: () -> Unit, shuffle: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    HomeButton(modifier.onFocusChanged { focused = it.isFocused }, onClick) {
        val ink = if (focused) FocusText else TextPrimary
        Row(
            Modifier.fillMaxSize().background(if (focused) Accent else SurfaceHighest),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shuffle) Icon(Icons.Rounded.Refresh, null, tint = ink)
            Copy(label, 15, color = ink)
        }
    }
}

@Composable
private fun MoodArt(mood: Mood, selected: Boolean, pair: Boolean, drift: State<Float>) {
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AsyncImage(mood.artwork, null, Modifier.fillMaxSize().graphicsLayer {
            scaleX = drift.value
            scaleY = scaleX
        }, contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Shade))
        Copy(mood.label, if (pair) 18 else 15, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
        if (selected) Icon(Icons.Rounded.Check, null,
            Modifier.align(Alignment.TopEnd).padding(6.dp).background(TileBase), tint = Accent)
    }
}

internal fun nextMood(at: Int, dx: Int, dy: Int, pair: Boolean): Int = when {
    at == 4 -> if (dy < 0) if (pair) 0 else 2 else 4
    pair && dy > 0 -> 4
    pair -> (at + dx).coerceIn(0, 3)
    dy != 0 -> (at + 2 * dy).coerceIn(0, 4)
    else -> (at + dx).coerceIn(at / 2 * 2, at / 2 * 2 + 1)
}

@Composable
internal fun ColumnScope.MoodGrid(current: Mood, onPick: (Mood) -> Unit) {
    val targets = remember { List(5) { FocusRequester() } }
    var at by remember { mutableIntStateOf(ticketMoods.indexOf(current).takeIf { it in 0..3 } ?: 0) }
    val reduced = reducedHomeMotion()
    val fade = homeTween()
    val entrance = remember(reduced) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(entrance) {
        withFrameNanos { }
        targets[at].requestFocus()
        if (!reduced) entrance.animateTo(1f, fade)
    }
    Column(
        Modifier.fillMaxWidth().weight(1f).background(SurfaceLow).padding(HomeGap)
            .onArrow { dx, dy ->
                targets[nextMood(at, dx, dy, false)].requestFocus()
                true
            },
        verticalArrangement = Arrangement.spacedBy(HomeGap),
    ) {
        Copy("Envie de…", 20)
        repeat(2) { row ->
            Row(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = entrance.value },
                horizontalArrangement = Arrangement.spacedBy(HomeGap),
            ) {
                repeat(2) { col ->
                    val index = row * 2 + col
                    val mood = ticketMoods[index]
                    HomeButton(
                        Modifier.weight(1f).fillMaxHeight().focusRequester(targets[index])
                            .onFocusChanged { if (it.isFocused) at = index }.semantics { selected = current == mood },
                        { onPick(mood) },
                    ) { drift -> MoodArt(mood, current == mood, false, drift) }
                }
            }
        }
        TurnButton("✦  Surprends-moi", Modifier.fillMaxWidth().height(40.dp).focusRequester(targets[4])
            .onFocusChanged { if (it.isFocused) at = 4 }, { onPick(Mood.Any) })
    }
}

@Composable
internal fun PairPicker(onDismiss: () -> Unit, onPick: (Mood, Mood) -> Unit) {
    val targets = remember { List(5) { FocusRequester() } }
    var first by remember { mutableStateOf<Mood?>(null) }
    var at by remember { mutableIntStateOf(0) }
    val reduced = reducedHomeMotion()
    val fade = homeTween()
    val entrance = remember(first, reduced) { Animatable(if (reduced) 1f else 0f) }
    fun back() {
        val initial = first
        if (initial == null) onDismiss()
        else {
            at = pairMoods.indexOf(initial)
            first = null
        }
    }
    BackHandler { back() }
    LaunchedEffect(entrance) {
        withFrameNanos { }
        targets[at].requestFocus()
        if (!reduced) entrance.animateTo(1f, fade)
    }
    Column(
        Modifier.fillMaxSize().background(Obsidian).padding(bottom = 51.dp)
            .onArrow { dx, dy ->
                targets[nextMood(at, dx, dy, true)].requestFocus()
                true
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Copy(if (first == null) "✦  À deux  ·  1 sur 2" else "✦  À deux  ·  2 sur 2  ·  Passe la télécommande", 17, color = Accent)
        Copy(if (first == null) "De quoi as-tu envie ?" else "Et toi, de quoi as-tu envie ?", 30)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = LocalHomeLayout.current.inset)
                .fillMaxHeight(.29f).graphicsLayer { alpha = entrance.value },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            pairMoods.forEachIndexed { index, mood ->
                HomeButton(
                    Modifier.weight(1f).fillMaxHeight().focusRequester(targets[index])
                        .onFocusChanged { if (it.isFocused) at = index },
                    {
                        val a = first
                        if (a == null) {
                            first = mood
                            at = 0
                        } else onPick(a, mood)
                    },
                ) { drift -> MoodArt(mood, false, true, drift) }
            }
        }
        TurnButton(if (first == null) "←  Annuler" else "←  Modifier la première envie",
            Modifier.width(if (first == null) 140.dp else 285.dp).height(40.dp).focusRequester(targets[4])
                .onFocusChanged { if (it.isFocused) at = 4 }, ::back)
    }
}
