package com.popcorn.live.ui.home

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.R
import com.popcorn.live.ui.media.rememberLoadedMediaCard
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary

private val TicketShade = Brush.verticalGradient(
    0f to Color(0x28111426), .44f to Color(0x99090A15), 1f to Color(0xFF0A0A16),
)
private val RevealEase = CubicBezierEasing(.16f, .88f, .25f, 1f)
private val MoodEase = CubicBezierEasing(.22f, .75f, .19f, 1f)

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
    images: HomeImages,
    matchesMood: Boolean,
    onTicket: () -> Unit,
    onOpinion: (() -> Unit)?,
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
        item != null && mood != Mood.Short && !matchesMood -> "Une autre envie ?"
        else -> hint ?: genre ?: "Un titre surprise à découvrir…"
    }
    val clue = when {
        mood != Mood.Any -> mood.label
        revealed && onOpinion != null -> "OK maintenu · Pourquoi ce titre ?"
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
    val cover = remember(ticket?.key, revealed) { Animatable(if (reduced) 1f else 0f) }
    val title = remember(ticket?.key, revealed) { Animatable(if (reduced || !revealed) 1f else 0f) }
    LaunchedEffect(cover) {
        cover.animateTo(1f, if (revealed) tween(570, easing = RevealEase) else tween(400, easing = MoodEase))
    }
    LaunchedEffect(title) { title.animateTo(1f, tween(460, easing = LinearOutSlowInEasing)) }
    HomeButton(target(HomeTarget.Ticket).fillMaxWidth().weight(1f), onTicket, zoom = 1.052f, onLongClick = onOpinion) { drift ->
        Column(Modifier.fillMaxSize().background(TileBase)) {
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                val poster = if (revealed) ticket?.image?.trim() else null
                val image = poster ?: mood.artwork
                AsyncImage(image, null, Modifier.fillMaxSize().graphicsLayer {
                    val progress = cover.value
                    val extra = if (revealed) 1f - progress else 0f
                    scaleX = drift.value * (1f + .22f * extra)
                    scaleY = scaleX
                    alpha = .18f + .82f * progress
                    // Hardware blur is available from Android 12. Avoid software blur on older TVs.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val radius = 6.dp.toPx() * extra
                        renderEffect = if (radius > .1f) BlurEffect(radius, radius) else null
                    }
                }, contentScale = ContentScale.Crop, placeholder = images.placeholder, error = images.placeholder,
                    onError = { if (poster != null) images.reject(poster) })
                Column(Modifier.fillMaxSize().background(TicketShade).padding(horizontal = 19.dp, vertical = 15.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Copy("✦  $clue", 15, Modifier.background(Color(0xDD121322)).padding(horizontal = 10.dp, vertical = 6.dp), Honey)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.BottomStart) {
                        Copy(copy, if (revealed) 35 else if (copy.length > 65) 22 else 25,
                            Modifier.graphicsLayer {
                                alpha = title.value
                                translationY = 9.6.dp.toPx() * (1f - title.value)
                            }, lines = if (revealed) 3 else 4,
                        )
                    }
                    if (ticket != null) {
                        val (meta, end) = remember(ticket, now) { ticket.ticketTiming(now) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Copy(meta, 16, Modifier.weight(1f))
                            if (end != null) Copy(end, 16, color = Honey)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(53.dp).background(Gold).drawBehind {
                    val ink = Color(0x504C310C)
                    val cut = Color(0xFF161620)
                    var x = 12.dp.toPx()
                    while (x < size.width - 12.dp.toPx()) {
                        drawLine(ink, Offset(x, 5.dp.toPx()), Offset(x + 6.dp.toPx(), 5.dp.toPx()), 2.dp.toPx())
                        x += 11.dp.toPx()
                    }
                    drawCircle(cut, 10.dp.toPx(), Offset.Zero)
                    drawCircle(cut, 10.dp.toPx(), Offset(size.width, 0f))
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            ) {
                if (revealed) Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = FocusText)
                Copy(action, 21, color = FocusText)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(54.5.dp), horizontalArrangement = Arrangement.spacedBy(HomeGap)) {
        TurnButton(if (mood == Mood.Any) "Mon envie" else mood.label,
            target(HomeTarget.Mood).weight(1f).fillMaxHeight(), onChoose, pivot = BottomCenter)
        TurnButton("Autre idée", target(HomeTarget.Shuffle).weight(1f).fillMaxHeight(), onSwap, shuffle = true, pivot = BottomCenter)
    }
}

@Composable
private fun TurnButton(
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
    shuffle: Boolean = false,
    pivot: TransformOrigin = TransformOrigin.Center,
) {
    var focused by remember { mutableStateOf(false) }
    HomeButton(modifier.onFocusChanged { focused = it.isFocused }, onClick, zoom = 1.057f, pivot = pivot) {
        val ink = if (focused) FocusText else TextPrimary
        Row(
            Modifier.fillMaxSize().background(if (focused) TextPrimary else Color(0xFF272938)),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shuffle) Icon(Icons.Rounded.Refresh, null, tint = ink)
            Copy(label, 18, color = ink)
        }
    }
}

@Composable
private fun MoodArt(mood: Mood, selected: Boolean, pair: Boolean, drift: State<Float>) {
    Box(Modifier.fillMaxSize()) {
        AsyncImage(mood.artwork, null, Modifier.fillMaxSize().graphicsLayer {
            scaleX = drift.value
            scaleY = scaleX
        }, contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Shade))
        Copy(mood.label, if (pair) 26 else 20, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
        if (selected) Icon(Icons.Rounded.Check, null,
            Modifier.align(Alignment.TopEnd).padding(6.dp).background(TileBase), tint = Honey)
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
    val entrance = remember { Animatable(.18f) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        targets[at].requestFocus()
        entrance.animateTo(1f, tween(400, easing = MoodEase))
    }
    Column(
        Modifier.fillMaxWidth().weight(1f).background(Color(0xF512141F)).padding(HomeGap)
            .onArrow { dx, dy ->
                targets[nextMood(at, dx, dy, false)].requestFocus()
                true
            },
        verticalArrangement = Arrangement.spacedBy(HomeGap),
    ) {
        Copy("Envie de…", 27)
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
        TurnButton("✦  Surprends-moi", Modifier.fillMaxWidth().height(56.dp).focusRequester(targets[4])
            .onFocusChanged { if (it.isFocused) at = 4 }, { onPick(Mood.Any) })
    }
}

@Composable
internal fun PairPicker(onDismiss: () -> Unit, onPick: (Mood, Mood) -> Unit) {
    val targets = remember { List(5) { FocusRequester() } }
    var first by remember { mutableStateOf<Mood?>(null) }
    var at by remember { mutableIntStateOf(0) }
    val entrance = remember(first) { Animatable(0f) }
    fun back() {
        val initial = first
        if (initial == null) onDismiss()
        else {
            at = pairMoods.indexOf(initial)
            first = null
        }
    }
    BackHandler { back() }
    LaunchedEffect(first) {
        withFrameNanos { }
        targets[at].requestFocus()
        entrance.animateTo(1f, tween(290, easing = HomeScroll))
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xFA0A0C15)).padding(bottom = 51.dp)
            .onArrow { dx, dy ->
                targets[nextMood(at, dx, dy, true)].requestFocus()
                true
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
    ) {
        Copy(if (first == null) "✦  À deux  ·  1 sur 2" else "✦  À deux  ·  2 sur 2  ·  Passe la télécommande", 21, color = Honey)
        Copy(if (first == null) "De quoi as-tu envie ?" else "Et toi, de quoi as-tu envie ?", 44)
        Row(Modifier.padding(vertical = 17.dp).graphicsLayer {
            alpha = .3f + .7f * entrance.value
            translationY = (1f - entrance.value) * 16.64.dp.toPx()
        }, horizontalArrangement = Arrangement.spacedBy(23.8.dp)) {
            pairMoods.forEachIndexed { index, mood ->
                HomeButton(
                    Modifier.width(266.dp).height(206.6.dp).focusRequester(targets[index])
                        .onFocusChanged { if (it.isFocused) at = index },
                    {
                        val a = first
                        if (a == null) {
                            first = mood
                            at = 0
                        } else onPick(a, mood)
                    },
                    zoom = 1.074f,
                ) { drift -> MoodArt(mood, false, true, drift) }
            }
        }
        TurnButton(if (first == null) "←  Annuler" else "←  Modifier la première envie",
            Modifier.width(345.dp).height(56.dp).focusRequester(targets[4])
                .onFocusChanged { if (it.isFocused) at = 4 }, ::back)
    }
}
