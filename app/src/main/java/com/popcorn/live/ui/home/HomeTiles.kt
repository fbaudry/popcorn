package com.popcorn.live.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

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
) {
    Text(
        text, modifier, style = MaterialTheme.typography.titleLarge, fontSize = size.sp,
        lineHeight = (size * 1.12f).sp, letterSpacing = (-size * .025f).sp, fontWeight = weight,
        color = color, maxLines = lines, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun HomeButton(
    modifier: Modifier,
    onClick: () -> Unit,
    zoom: Float = 1.04f,
    content: @Composable BoxScope.(Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale = animateFloatAsState(
        if (focused) zoom else 1f,
        tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing), label = "Home focus",
    )
    Box(
        modifier.onFocusChanged { focused = it.isFocused }
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clipToBounds()
            .border(if (focused) 3.dp else 1.dp, if (focused) CinemaFocus else Color.White.copy(.16f))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content(focused) }
}

@Composable
internal fun Artwork(image: String?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(TileBase)) {
        if (!image.isNullOrBlank()) {
            AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Shade))
    }
}

@Composable
internal fun HomePoster(card: HomeCard, modifier: Modifier, wide: Boolean, onClick: () -> Unit) {
    HomeButton(modifier, onClick) {
        val door = card == HomeCard.Pairing || card is HomeCard.More || card == HomeCard.Browse
        if (door) Box(Modifier.fillMaxSize().background(Gold)) else Artwork(card.image)
        Column(
            Modifier.align(if (door) Alignment.Center else Alignment.BottomStart)
                .padding(if (wide) 14.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Copy(card.title, if (wide) 23 else 17, color = if (door) FocusText else TextPrimary, lines = 2)
            Copy(card.caption, if (wide) 16 else 14, color = if (door) FocusText else TextSecondary, weight = FontWeight.Medium)
            if (card is HomeCard.Resume && card.progress.durationMillis > 0) {
                ProgressLine(card.progress.positionMillis.toFloat() / card.progress.durationMillis)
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
