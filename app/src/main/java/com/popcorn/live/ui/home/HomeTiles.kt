package com.popcorn.live.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

// Compatibility aliases for the shared catalog controls.
internal val Honey = Accent
internal val TileBase = SurfaceHigh
internal val Shade = Brush.verticalGradient(0f to Color.Transparent, .43f to Obsidian.copy(.24f), 1f to Obsidian.copy(.96f))
internal val Gold: Brush = SolidColor(Accent)

@Composable
internal fun Copy(
    text: String,
    size: Int,
    modifier: Modifier = Modifier,
    color: Color = TextPrimary,
    lines: Int = 1,
    weight: FontWeight = FontWeight.SemiBold,
) {
    Text(
        text, modifier, style = MaterialTheme.typography.titleLarge, fontSize = size.sp,
        lineHeight = (size * 1.12f).sp, letterSpacing = 0.sp, fontWeight = weight,
        color = color, maxLines = lines, overflow = TextOverflow.Ellipsis,
    )
}

internal fun Modifier.homeFocusOutline(focused: Boolean): Modifier = drawWithContent {
    drawContent()
    if (focused && size.minDimension > 0f) {
        val edge = 2.dp.toPx().coerceAtLeast(1f)
        // The ring is immediate, outside the artwork layer, and does not change hit bounds.
        drawRect(Accent.copy(.12f), style = Stroke(edge * 5f))
        drawRect(Accent.copy(.24f), style = Stroke(edge * 3f))
        val inside = Size((size.width - edge).coerceAtLeast(0f), (size.height - edge).coerceAtLeast(0f))
        val origin = Offset(edge / 2, edge / 2)
        drawRect(Obsidian, origin, inside, style = Stroke(edge * 1.7f))
        drawRect(Accent, origin, inside, style = Stroke(edge))
    }
}

@Composable
internal fun HomeButton(
    modifier: Modifier,
    onClick: () -> Unit,
    zoom: Float = PopcornMotion.ARTWORK_FOCUS_SCALE,
    @Suppress("UNUSED_PARAMETER") pivot: TransformOrigin = TransformOrigin.Center,
    content: @Composable BoxScope.(State<Float>) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val drift = animateFloatAsState(
        if (focused && !reducedHomeMotion()) zoom.coerceIn(1f, PopcornMotion.ARTWORK_FOCUS_SCALE) else 1f,
        homeTween(PopcornMotion.FOCUS_MILLIS), label = "Home artwork",
    )
    Box(
        modifier.onFocusChanged { focused = it.isFocused }.homeFocusOutline(focused)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content(drift) }
}

@Composable
internal fun Artwork(image: String?, modifier: Modifier = Modifier, drift: State<Float>? = null) {
    Box(modifier.fillMaxSize().clipToBounds().background(TileBase)) {
        if (!image.isNullOrBlank()) {
            AsyncImage(
                image, null, Modifier.fillMaxSize().then(if (drift == null) Modifier else Modifier.graphicsLayer {
                    scaleX = drift.value
                    scaleY = scaleX
                }),
                contentScale = ContentScale.Crop,
            )
        }
        Box(Modifier.fillMaxSize().background(Shade))
    }
}

@Composable
internal fun HomePoster(
    card: HomeCard,
    modifier: Modifier,
    wide: Boolean,
    shelf: HomeShelf? = null,
    paired: Boolean = false,
    pivot: TransformOrigin = TransformOrigin.Center,
    onClick: () -> Unit,
) {
    val rail = shelf != null
    HomeButton(modifier, onClick, pivot = pivot) { drift ->
        if (card is HomeCard.More && shelf != null && shelf.doorwayCards.isNotEmpty()) {
            Doorway(shelf, drift)
            return@HomeButton
        }
        val door = card == HomeCard.Pairing || card is HomeCard.More || card == HomeCard.Browse
        if (door) Box(Modifier.fillMaxSize().background(Accent)) else Artwork(card.image, drift = drift)
        if (paired) Copy("✦  Votre film", 14, Modifier.align(Alignment.TopStart).padding(10.dp).background(Accent).padding(6.dp), FocusText)
        Column(
            Modifier.align(if (door) Alignment.Center else Alignment.BottomStart)
                .padding(if (wide) 12.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Copy(card.title, if (wide && !rail) 20 else 17,
                color = if (door) FocusText else TextPrimary, lines = 2)
            Copy(card.caption, 15, color = if (door) FocusText else TextSecondary, weight = FontWeight.Medium)
            if (card is HomeCard.Resume && card.progress.durationMillis > 0) {
                ProgressLine(card.progress.positionMillis.toFloat() / card.progress.durationMillis)
            }
        }
    }
}

internal fun miniatures(cards: List<HomeCard>): List<HomeCard> =
    if (cards.size >= 6) listOf(cards[0], cards[1], cards[4], cards[5]) else cards.take(4)

@Composable
internal fun Doorway(shelf: HomeShelf, focus: State<Float>? = null) {
    val cards = shelf.doorwayCards
    val tiles = remember(cards) { miniatures(cards) }
    Row(Modifier.fillMaxSize().background(Accent).padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.fillMaxWidth(.475f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val rows = if (tiles.size == 3) listOf(tiles.take(1), tiles.drop(1)) else tiles.chunked(2)
            rows.forEach { row ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { card ->
                        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds().background(SurfaceHighest)) {
                            if (card.image != null) AsyncImage(
                                card.image, null, Modifier.fillMaxSize().graphicsLayer {
                                    scaleX = focus?.value ?: 1f
                                    scaleY = scaleX
                                }, contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Copy("→", 22, color = FocusText)
            Column {
                Copy("Tout voir", 17, color = FocusText)
                Copy(shelf.doorwayCaption, 14, color = FocusText, weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun ProgressLine(value: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).background(OutlineGhost)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(4.dp).background(Accent))
    }
}
