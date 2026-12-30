package com.popcorn.live.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import com.popcorn.live.ui.live.onRemoteHold
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.MediaTile
import com.popcorn.live.ui.media.TileFormat
import com.popcorn.live.ui.media.galleryCaption
import com.popcorn.live.ui.media.tileHeading
import com.popcorn.live.ui.media.tileCaption
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

internal val BottomCenter = TransformOrigin(.5f, 1f)
internal val Honey = Color(0xFFFFDF9F)
internal val TileBase = Color(0xFF202633)
internal val Shade = Brush.verticalGradient(0f to Color.Transparent, .43f to Color(0x33040912), 1f to Color(0xFA050813))
internal val Gold = Brush.horizontalGradient(listOf(Color(0xFFFFDEA5), Color(0xFFFFF0C7), Color(0xFFFFDA88)))

@Composable
internal fun Copy(
    text: String,
    size: Int,
    modifier: Modifier = Modifier,
    color: Color = TextPrimary,
    lines: Int = 1,
    weight: FontWeight = FontWeight.SemiBold,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    Text(
        text, modifier, style = MaterialTheme.typography.titleLarge, fontSize = size.sp,
        lineHeight = (size * 1.12f).sp, letterSpacing = (-size * .035f).sp, fontWeight = weight,
        color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = textAlign,
    )
}

private val StillArtwork = object : State<Float> { override val value = 1f }
private val Rise = CubicBezierEasing(.24f, .62f, .22f, 1f)
private val Glide = CubicBezierEasing(.2f, .8f, .23f, 1f)
private fun focusTween(focused: Boolean) =
    tween<Float>(if (focused) 385 else 308, easing = if (focused) Rise else Glide)

@Composable
internal fun HomeButton(
    modifier: Modifier,
    onClick: () -> Unit,
    zoom: Float = 1.061f,
    pivot: TransformOrigin = TransformOrigin.Center,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.(State<Float>) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val activation = if (onLongClick != null) {
        // Fire OS can send FLAG_LONG_PRESS before the Compose timeout.
        Modifier.onRemoteHold(Key.DirectionCenter, enabled = focused,
            onShortPress = onClick, onLongPress = onLongClick)
            .combinedClickable(role = Role.Button, onClick = onClick,
                onLongClickLabel = "Pourquoi ce titre ? Donner mon avis", onLongClick = onLongClick)
    } else Modifier.clickable(role = Role.Button, onClick = onClick)
    if (compactHomeLayers) {
        // Most posters never receive focus. Start their animation from rest only on first use.
        var visited by remember { mutableStateOf(false) }
        val scale = if (visited && !reducedHomeMotion()) {
            val motion = remember { Animatable(1f) }
            LaunchedEffect(focused, zoom) {
                motion.animateTo(if (focused) zoom else 1f, focusTween(focused))
            }
            motion.asState()
        } else StillArtwork
        Box(
            modifier.onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) visited = true
            }
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value; transformOrigin = pivot }
                .drawWithContent {
                    drawContent()
                    if (focused) {
                        val edge = 2.dp.toPx().coerceAtLeast(1f)
                        drawRect(Color(0x44FFDBA7), style = Stroke(edge * 3f))
                        if (pivot.pivotFractionY == 1f) {
                            drawRect(Color(0xFFF0F5FF), Offset(edge / 2, edge / 2),
                                Size(size.width - edge, size.height - edge), style = Stroke(edge))
                        } else drawRect(Color(0xFFF0F5FF), style = Stroke(edge))
                    }
                }
                .then(activation),
            contentAlignment = Alignment.Center,
        ) { content(StillArtwork) }
        return
    }
    val reduced = reducedHomeMotion()
    val scale = animateFloatAsState(
        if (focused && !reduced) zoom else 1f, focusTween(focused), label = "Home focus",
    )
    val glow = animateFloatAsState(if (focused) 1f else 0f, tween(170), label = "Home outline")
    val drift = animateFloatAsState(
        if (focused && !reduced) 1.023f else 1f, tween(520, easing = Glide), label = "Home artwork",
    )
    Box(
        modifier.onFocusChanged { focused = it.isFocused }.zIndex(if (focused) 1f else 0f)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value; transformOrigin = pivot }
            .then(activation),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) { content(drift) }
        // The small overlay is redrawn independently of text, logos and artwork.
        Box(Modifier.matchParentSize().graphicsLayer { alpha = glow.value }.drawBehind {
            val edge = 2.dp.toPx().coerceAtLeast(1f)
            for (i in 1..5) {
                val d = edge * i
                drawRect(Color(0xFFFFDBA7), Offset(-d, -d), Size(size.width + d * 2, size.height + d * 2),
                    alpha = .28f / i, style = Stroke(edge * 1.5f))
            }
            drawRect(Color(0xFFF0F5FF), Offset(edge / 2, edge / 2),
                Size(size.width - edge, size.height - edge), style = Stroke(edge))
        })
    }
}

@Composable
internal fun Artwork(
    image: String?,
    modifier: Modifier = Modifier,
    drift: State<Float>? = null,
    images: HomeImages? = null,
) {
    // Keep the shade fixed over the moving image without measuring two extra boxes.
    val surface = modifier.fillMaxSize().background(TileBase).drawWithContent {
        drawContent()
        drawRect(Shade)
    }
    val url = image?.trim()
    if (url.isNullOrEmpty()) {
        val decor = images?.placeholder
        if (decor == null) Box(surface)
        else Image(decor, null, surface, contentScale = ContentScale.Crop)
        return
    }
    AsyncImage(
        url, null, surface.then(if (drift == null || drift === StillArtwork) Modifier else Modifier.graphicsLayer {
            scaleX = drift.value
            scaleY = scaleX
        }),
        contentScale = ContentScale.Crop,
        placeholder = images?.placeholder,
        error = images?.placeholder,
        onError = { images?.reject(url) },
    )
}

@Composable
internal fun HomePoster(
    card: HomeCard,
    modifier: Modifier,
    wide: Boolean,
    shelf: HomeShelf? = null,
    paired: Boolean = false,
    fullHeight: Boolean = false,
    images: HomeImages? = null,
    onLongClick: (() -> Unit)? = null,
    pivot: TransformOrigin = TransformOrigin.Center,
    onClick: () -> Unit,
) {
    val rail = shelf != null
    val zoom = when {
        rail -> 1.061f
        !wide -> 1.047f
        // Leave room above a bottom-anchored tile, including the single full-height poster.
        fullHeight -> 1.026f
        pivot != TransformOrigin.Center -> 1.055f
        else -> 1.052f
    }
    HomeButton(modifier, onClick, zoom, pivot, onLongClick) { drift ->
        if (card is HomeCard.More && shelf != null && shelf.doorwayCards.isNotEmpty()) {
            Doorway(shelf, drift)
            return@HomeButton
        }
        if (card is HomeCard.Title || card is HomeCard.Resume) {
            val format = when {
                rail -> TileFormat.Shelf
                fullHeight -> TileFormat.Hero
                wide -> TileFormat.Wide
                else -> TileFormat.Cover
            }
            HomeMediaTile(card, format, images, drift, paired)
            if (card is HomeCard.Resume && card.progress.durationMillis > 0) {
                ProgressLine(card.progress.positionMillis.toFloat() / card.progress.durationMillis,
                    Modifier.align(Alignment.BottomStart))
            }
            return@HomeButton
        }
        val door = card == HomeCard.Pairing || card is HomeCard.More || card == HomeCard.Browse
        if (door && images == null) Box(Modifier.fillMaxSize().background(Gold))
        else Artwork(card.image, drift = drift, images = images)
        Column(
            Modifier.align(if (door) Alignment.Center else Alignment.BottomStart)
                .padding(if (wide) 14.dp else 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Copy(card.title, if (wide && !rail) 26 else 20,
                color = if (door && images == null) FocusText else TextPrimary, lines = if (rail) 2 else 3)
            Copy(card.caption, if (wide && !rail) 18 else 15, color = if (door && images == null) FocusText else TextSecondary, weight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun HomeMediaTile(
    card: HomeCard,
    format: TileFormat,
    images: HomeImages?,
    drift: State<Float>? = null,
    paired: Boolean = false,
) {
    val item = (card as? HomeCard.Title)?.item
    val title = remember(item, card.title) {
        if (item == null) card.title else card.title.tileHeading(item.releaseDate)
    }
    val caption = remember(card, format) {
        when {
            card !is HomeCard.Title -> card.caption
            format == TileFormat.Cover -> galleryCaption(card.item)
            else -> tileCaption(card.item, card.durationMillis)
        }
    }
    val agreement = when {
        !paired -> null
        item?.kind == MediaKind.Series -> "Votre série"
        else -> "Votre film"
    }
    MediaTile(card.image, title, caption, format, drift = drift,
        agreement = agreement, onFailure = images?.let { it::reject })
}

internal fun miniatures(cards: List<HomeCard>): List<HomeCard> =
    if (cards.size >= 6) listOf(cards[0], cards[1], cards[4], cards[5]) else cards.take(4)

@Composable
internal fun Doorway(shelf: HomeShelf, focus: State<Float>? = null) {
    val cards = shelf.doorwayCards
    val tiles = remember(cards) { miniatures(cards) }
    Row(Modifier.fillMaxSize().background(Gold).padding(horizontal = 18.dp, vertical = 19.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(Modifier.fillMaxWidth(.475f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val rows = if (tiles.size == 3) listOf(tiles.take(1), tiles.drop(1)) else tiles.chunked(2)
            rows.forEachIndexed { y, row ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEachIndexed { x, card ->
                        Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                            val delta = ((focus?.value ?: 1f) - 1f) * 2.17f
                            translationX = if (row.size == 1) 0f else size.width * delta * (2 * x - 1)
                            translationY = if (rows.size == 1) 0f else size.height * delta * (2 * y - 1)
                        }.background(Color(0xFF5D4B37))) {
                            if (card.image != null) AsyncImage(card.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Copy("→", 30, color = FocusText)
            Column {
                Copy("Tout voir", 23, color = FocusText)
                Copy(shelf.doorwayCaption, 17, color = Color(0xFF594024), weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun ProgressLine(value: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(.32f))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(4.dp).background(Honey))
    }
}
