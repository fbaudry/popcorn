package com.popcorn.live.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.theme.PopcornMotion

internal val CinemaGold = Color(0xFFFFE2A6)

// The inset belongs to the target, so zooming never displaces a neighbour or its hit area.
@Composable
internal fun Modifier.cinemaTileFocus(
    focused: Boolean,
    inset: Dp = 6.dp,
    zoom: Float = 1.02f,
): Modifier {
    val progress = animateFloatAsState(
        if (focused) 1f else 0f, tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing),
        label = "cinemaFocus",
    )
    return padding(inset).graphicsLayer {
        scaleX = 1f + (zoom - 1f) * progress.value
        scaleY = scaleX
    }.drawBehind {
        if (progress.value > 0f) {
            val edge = 2.dp.toPx()
            val origin = Offset(-edge, -edge)
            val bounds = Size(size.width + 2 * edge, size.height + 2 * edge)
            drawRect(CinemaGold, origin, bounds, alpha = .2f * progress.value, style = Stroke(2 * edge))
            drawRect(CinemaGold, origin, bounds, alpha = progress.value, style = Stroke(.75f * edge))
        }
    }
}
