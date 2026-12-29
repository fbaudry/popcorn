package com.popcorn.live.ui.home

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.live.programmeClockLabel
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

internal fun Modifier.onArrow(move: (Int, Int) -> Boolean) = onPreviewKeyEvent {
    if (it.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
    when (it.nativeKeyEvent.keyCode) {
        KeyEvent.KEYCODE_DPAD_DOWN -> move(0, 1)
        KeyEvent.KEYCODE_DPAD_UP -> move(0, -1)
        KeyEvent.KEYCODE_DPAD_LEFT -> move(-1, 0)
        KeyEvent.KEYCODE_DPAD_RIGHT -> move(1, 0)
        else -> false
    }
}

private val PeekShade = Brush.verticalGradient(
    0f to Color.Transparent, .42f to Obsidian.copy(.12f), 1f to Obsidian,
)

@Composable
private fun PeekFrame(
    caption: String,
    cue: String,
    shown: Boolean,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().clipToBounds().drawWithContent { if (shown) drawContent() }
            .padding(top = 4.dp).clearAndSetSemantics { },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(29.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Copy(caption, 18, Modifier.weight(2f, fill = false))
            Box(Modifier.weight(1f).height(1.dp).background(OutlineGhost))
            Copy(cue, 15, color = Accent)
        }
        Box(Modifier.fillMaxSize()) {
            content()
            Box(Modifier.fillMaxSize().background(PeekShade))
        }
    }
}

@Composable
internal fun GuidePeek(
    channels: List<LiveChannel>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
    shown: Boolean,
) {
    PeekFrame("Grille des programmes", "↓  Voir le guide", shown) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            channels.take(2).forEach { channel ->
                val guide = guides[channel.streamId]
                Row(Modifier.fillMaxWidth().height(31.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(.24f).fillMaxHeight().background(TileBase).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Copy(catalogDisplayTitle(channel.name), 15)
                    }
                    PeekProgramme(guide?.now(now), Modifier.weight(.40f), true)
                    PeekProgramme(guide?.next(now), Modifier.weight(.36f), false)
                }
            }
            if (channels.isEmpty()) Copy("Voir les chaînes", 16)
        }
    }
}

@Composable
private fun PeekProgramme(programme: LiveProgramme?, modifier: Modifier, current: Boolean) {
    Row(
        modifier.fillMaxHeight().background(if (current) SurfaceHighest else TileBase).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (programme != null) {
            Copy(programmeClockLabel(programme.startAtMillis), 15, color = TextSecondary, weight = FontWeight.Medium)
        }
        Copy(programme?.title ?: "Programme indisponible", 15)
    }
}

@Composable
internal fun ShelfPeek(shelves: List<HomeShelf>, places: HomePlaces, shown: Boolean, open: Boolean) {
    // The blurred bottom edge does not have to follow the cursor while browsing full rows.
    val layout = LocalHomeLayout.current
    val (first, left) = remember(shelves, places, open) {
        val shelf = shelves[places.row(shelves)]
        shelf to places.position(shelf).left
    }
    val noun = if (first.discover) "sélection" else "rubrique"
    val count = if (shelves.size == 1) "1 $noun" else "les ${shelves.size} ${noun}s"
    PeekFrame(first.title, "↓  Explorer $count", shown) {
        Row(
            Modifier.fillMaxWidth().wrapContentWidth(Alignment.Start, unbounded = true)
                .wrapContentHeight(Alignment.Top, unbounded = true).height(layout.cardHeight),
            horizontalArrangement = Arrangement.spacedBy(layout.cardGap),
        ) {
            first.cards.drop(left).take(5).forEach { card ->
                Box(Modifier.width(layout.cardWidth).fillMaxHeight()) {
                    when {
                        card is HomeCard.More && first.doorwayCards.isNotEmpty() -> Doorway(first)
                        card == HomeCard.Pairing || card is HomeCard.More ->
                            Copy(card.title, 17, Modifier.fillMaxSize().background(Accent).padding(10.dp), FocusText, 2)
                        card.image != null -> Artwork(card.image)
                        else -> Copy(card.title, 16, Modifier.fillMaxSize().background(TileBase).padding(10.dp), TextPrimary, 2)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeShelves(
    shelves: List<HomeShelf>,
    places: HomePlaces,
    visible: Boolean,
    travel: HomeTravel,
    onBack: () -> Unit,
    onClick: (HomeShelf, HomeCard) -> Unit,
) {
    val layout = LocalHomeLayout.current
    val row = places.row(shelves)
    val shelf = shelves[row]
    val current = places.position(shelf)
    val first = firstVisibleShelf(row, shelves.size)
    val scroll = animateFloatAsState(first.toFloat(), homeTween(PopcornMotion.FOCUS_MILLIS), label = "Shelf row")
    val targets = remember(shelves) { shelves.map { row -> row.cards.map { FocusRequester() } } }
    LaunchedEffect(visible, targets, row, current.column) {
        if (visible) targets[row][current.column].requestFocus()
    }
    Row(
        Modifier.offset(y = layout.bannerTop).fillMaxWidth().height(layout.bannerHeight).padding(horizontal = layout.inset)
            .then(travel.layer(HomeLayer.Banner)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Copy(if (shelf.discover) "À découvrir" else "Ciné & séries", 30)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Copy(shelf.cards[current.column].title, 17)
        }
        Copy("Rubrique ${(row + 1).toString().padStart(2, '0')} / ${shelves.size}", 15, color = TextSecondary)
    }
    Box(
        Modifier.offset(y = layout.shelfTop).fillMaxWidth().height(layout.rowStep * 2)
            .then(travel.layer(HomeLayer.Rows)).clipToBounds()
            .onArrow { dx, dy ->
                val from = places.row(shelves)
                if (dy < 0 && from == 0) {
                    onBack()
                } else {
                    val destination = shelves[(from + dy).coerceIn(shelves.indices)]
                    places.select(destination, places.position(destination).column + dx)
                }
                true
            },
    ) {
        for (index in (first - 1).coerceAtLeast(0)..minOf(first + 1, shelves.lastIndex)) {
            val item = shelves[index]
            key(item.id) {
                val opacity = animateFloatAsState(if (row == index) 1f else .72f, homeTween(), label = "Active shelf")
                Column(
                    Modifier.fillMaxWidth().height(layout.rowStep).offset(y = layout.rowStep * (index - first)).graphicsLayer {
                        translationY = (first - scroll.value) * layout.rowStep.toPx()
                        alpha = opacity.value
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }.focusProperties { canFocus = visible && index >= first },
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(layout.stripTop).padding(start = layout.inset),
                        horizontalArrangement = Arrangement.spacedBy(17.dp),
                    ) {
                        Copy(item.title, 18, Modifier.weight(1f, fill = false))
                        if (item.collection.isNotEmpty()) Copy(quantity(item.collection.size), 15, color = TextSecondary)
                    }
                    ShelfStrip(item, targets[index], places, onClick)
                }
            }
        }
    }
}

internal fun quantity(count: Int) = if (count == 1) "1 titre" else "$count titres"

private class DoorCoordinates(var layout: LayoutCoordinates? = null)

@Composable
private fun ShelfStrip(
    shelf: HomeShelf,
    targets: List<FocusRequester>,
    places: HomePlaces,
    onClick: (HomeShelf, HomeCard) -> Unit,
) {
    val layout = LocalHomeLayout.current
    val left by remember(shelf, places) { derivedStateOf { places.position(shelf).left } }
    val scroll = animateFloatAsState(left.toFloat(), homeTween(PopcornMotion.FOCUS_MILLIS), label = "Shelf strip")
    Row(
        Modifier.fillMaxWidth().height(layout.cardHeight).wrapContentWidth(Alignment.Start, unbounded = true)
            .graphicsLayer { translationX = layout.inset.toPx() - scroll.value * (layout.cardWidth + layout.cardGap).toPx() },
        horizontalArrangement = Arrangement.spacedBy(layout.cardGap),
    ) {
        shelf.cards.forEachIndexed { x, card ->
            // The position is sampled only on OK, including any interrupted translation.
            val door = if (card is HomeCard.More) remember { DoorCoordinates() } else null
            HomePoster(
                card,
                Modifier.width(layout.cardWidth).fillMaxHeight().focusRequester(targets[x])
                    .onFocusChanged { if (it.isFocused) places.select(shelf, x) }
                    .then(if (door == null) Modifier else Modifier.onGloballyPositioned { door.layout = it }),
                wide = true,
                shelf = shelf,
                paired = shelf.paired && x == 1,
            ) {
                val bounds = door?.layout?.takeIf { it.isAttached }?.boundsInWindow()
                onClick(if (bounds == null) shelf else shelf.copy(origin = bounds), card)
            }
        }
    }
}
