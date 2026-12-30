package com.popcorn.live.ui.home

import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.font.FontWeight
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.ui.live.programmeClockLabel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.media.TileFormat
import com.popcorn.live.ui.media.galleryCaption
import com.popcorn.live.ui.media.tileHeading
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.FocusText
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
    0f to Color.Transparent, .42f to Color(0x3010131E), 1f to Color(0xFF10131E),
)

@Composable
private fun PeekFrame(
    caption: String,
    cue: String,
    shown: Boolean,
    selectedPoster: (() -> HomeCard.Title?)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().clipToBounds().drawWithContent { if (shown) drawContent() }
            .padding(top = 12.dp).clearAndSetSemantics { },
        verticalArrangement = Arrangement.spacedBy(9.7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(37.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Reserve the down cue first, even for long titles and enlarged text.
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val selection = if (shown) selectedPoster?.invoke() else null
                val label = Modifier.widthIn(max = 775.dp)
                if (selection == null) Copy(caption, 24, label) else GalleryLabel(selection, label)
                Box(Modifier.weight(1f).height(1.dp).background(Color.White.copy(.24f)))
            }
            Copy(cue, 17, color = Honey)
        }
        Box(Modifier.fillMaxSize()) {
            content()
            Box(Modifier.fillMaxSize().background(PeekShade))
        }
    }
}

@Composable
private fun GalleryLabel(card: HomeCard.Title, modifier: Modifier) {
    val title = remember(card) { card.title.tileHeading(card.item.releaseDate) }
    val metadata = remember(card) { galleryCaption(card.item) }
    // Replace the copy immediately. Only the new line moves, never the posters
    // or the rail. Repeated keys cancel the previous animation.
    val reduced = reducedHomeMotion()
    val reveal = remember(card.key, reduced) { Animatable(if (reduced) 1f else 0f) }
    if (!reduced) LaunchedEffect(reveal) {
        reveal.animateTo(1f, tween(215, easing = LinearOutSlowInEasing))
    }
    Row(
        modifier.graphicsLayer {
            alpha = .54f + .46f * reveal.value
            translationY = 2.56.dp.toPx() * (1f - reveal.value)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
        horizontalArrangement = Arrangement.spacedBy(17.6.dp),
    ) {
        Copy(title, 25, Modifier.weight(1f, fill = false).alignByBaseline(), weight = FontWeight.Bold)
        Copy(metadata, 17, Modifier.widthIn(max = 335.dp).alignByBaseline(), Color(0xFFD3D7E3))
    }
}

@Composable
internal fun GuidePeek(
    channels: List<LiveChannel>,
    guideFor: (Int) -> LiveProgrammeGuide?,
    now: Long,
    shown: Boolean,
) {
    PeekFrame("Grille des programmes", "↓  Voir le guide", shown) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            channels.take(2).forEach { channel ->
                val guide = guideFor(channel.streamId)
                Row(Modifier.fillMaxWidth().height(35.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(.24f).fillMaxHeight().background(TileBase).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Copy(catalogDisplayTitle(channel.name), 17)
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
        modifier.fillMaxHeight().background(if (current) Color(0xFF423938) else TileBase).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (programme != null) {
            Copy(programmeClockLabel(programme.startAtMillis), 15, color = TextSecondary, weight = FontWeight.Medium)
        }
        Copy(programme?.title ?: "Programme indisponible", 17)
    }
}

@Composable
internal fun ShelfPeek(
    shelves: List<HomeShelf>,
    places: HomePlaces,
    shown: Boolean,
    open: Boolean,
    images: HomeImages,
    selectedPoster: () -> HomeCard.Title?,
) {
    // The blurred bottom edge does not have to follow the cursor while browsing full rows.
    val (first, left) = remember(shelves, places, open) {
        val shelf = shelves[places.row(shelves)]
        shelf to places.position(shelf).left
    }
    val noun = if (first.discover) "sélection" else "rubrique"
    val count = if (shelves.size == 1) "1 $noun" else "les ${shelves.size} ${noun}s"
    PeekFrame(first.title, "↓  Explorer $count", shown, selectedPoster) {
        val covers = remember(first, left, images, images.failed) { images.preview(first, left) }
        if (covers.isEmpty()) {
            Artwork(null, images = images)
            return@PeekFrame
        }
        Row(
            Modifier.fillMaxWidth().wrapContentWidth(Alignment.Start, unbounded = true)
                .wrapContentHeight(Alignment.Top, unbounded = true).height(CardHeight),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            covers.forEach { card ->
                Box(Modifier.width(CardWidth).fillMaxHeight()) {
                    if (card is HomeCard.Title || card is HomeCard.Resume) {
                        HomeMediaTile(card, TileFormat.Shelf, images)
                    } else Artwork(card.image, images = images)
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
    onCategories: (() -> Unit)? = null,
    rowLimit: Int = 2,
) {
    val row = places.row(shelves)
    val shelf = shelves[row]
    val current = places.position(shelf)
    val first = firstVisibleShelf(row, shelves.size)
    val scroll = animateFloatAsState(first.toFloat(), tween(290, easing = HomeScroll), label = "Shelf row")
    Row(
        Modifier.offset(y = 129.28.dp).fillMaxWidth().height(49.66.dp).padding(horizontal = HomeInset)
            .then(travel.layer(HomeLayer.Banner)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Copy(if (shelf.discover) "À découvrir" else "Ciné & séries", 46)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Copy(shelf.cards[current.column].title, 21)
        }
        Copy("Rubrique ${(row + 1).toString().padStart(2, '0')} / ${shelves.size}", 18, color = TextSecondary)
    }
    Box(
        Modifier.offset(y = ShelfTop).fillMaxWidth().height(RowStep * 2 + 20.dp)
            .then(travel.layer(HomeLayer.Rows)).clipToBounds()
            .onArrow { dx, dy ->
                val from = places.row(shelves)
                if (dx < 0 && onCategories != null && places.position(shelves[from]).column == 0) {
                    onCategories()
                } else if (dy < 0 && from == 0) {
                    onBack()
                } else {
                    val destination = shelves[(from + dy).coerceIn(shelves.indices)]
                    places.select(destination, places.position(destination).column + dx)
                }
                true
            },
    ) {
        // Only a hidden, stationary panel may prepare a single row. During travel we also
        // retain the outgoing row until it clears the viewport.
        val rows = if (!visible && rowLimit == 1) first..first
        else (first - 1).coerceAtLeast(0)..minOf(first + 1, shelves.lastIndex)
        for (index in rows) {
            val item = shelves[index]
            key(item.id) {
                val targets = remember(item.cards.size) { List(item.cards.size) { FocusRequester() } }
                if (visible && index == row) {
                    LaunchedEffect(targets, current.column) { targets[current.column].requestFocus() }
                }
                val opacity = animateFloatAsState(if (row == index) 1f else .72f, tween(190), label = "Active shelf")
                Column(
                    Modifier.fillMaxWidth().height(RowStep).graphicsLayer {
                        translationY = (index - scroll.value) * RowStep.toPx()
                        alpha = opacity.value
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                        // Only a vertical D-pad action changes the row. When a card leaves
                        // the horizontal window, native focus restoration must stay here.
                        .focusProperties { canFocus = visible && index == row },
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(StripTop).padding(start = HomeInset).then(travel.layer(HomeLayer.Labels)),
                        horizontalArrangement = Arrangement.spacedBy(17.dp),
                    ) {
                        Copy(item.title, 24, Modifier.weight(1f, fill = false))
                        if (item.collection.isNotEmpty()) Copy(quantity(item.collection.size), 17, color = TextSecondary)
                    }
                    ShelfStrip(item, targets, places, onClick)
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
    val left by remember(shelf, places) { derivedStateOf { places.position(shelf).left } }
    val scroll = animateFloatAsState(left.toFloat(), tween(290, easing = HomeScroll), label = "Shelf strip")
    // Keep the outgoing and partially visible cards. Match Row's pixel rounding for the
    // omitted slots so moving the window neither remeasures blanks nor shifts any poster.
    val start = (left - 1).coerceAtLeast(0)
    val end = minOf(left + SHELF_CAPACITY, shelf.cards.lastIndex)
    val skipped = if (LocalLayoutDirection.current == LayoutDirection.Ltr) start else -start
    Row(
        Modifier.fillMaxWidth().height(CardHeight).wrapContentWidth(Alignment.Start, unbounded = true)
            .graphicsLayer {
                val prefix = skipped * (CardWidth.roundToPx() + CardGap.roundToPx())
                translationX = prefix + HomeInset.toPx() - scroll.value * (CardWidth + CardGap).toPx()
            },
        horizontalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        for (x in start..end) key(x) {
            val card = shelf.cards[x]
            // The position is sampled only on OK, including any interrupted translation.
            val door = if (card is HomeCard.More) remember { DoorCoordinates() } else null
            HomePoster(
                card,
                Modifier.width(CardWidth).fillMaxHeight().focusRequester(targets[x])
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
