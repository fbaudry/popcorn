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
import androidx.compose.animation.core.CubicBezierEasing

private val TileGlide = CubicBezierEasing(.2f, .8f, .23f, 1f)

internal val CinemaGold = Color(0xFFFFE2A6)

// The inset belongs to the target, so zooming never displaces a neighbour or its hit area.
@Composable
internal fun Modifier.cinemaTileFocus(
    focused: Boolean,
    inset: Dp = 6.dp,
    zoom: Float = 1.02f,
): Modifier {
    val progress = animateFloatAsState(
        if (focused) 1f else 0f, tween(if (focused) 385 else 308, easing = TileGlide),
        label = "cinemaFocus",
    )
    return padding(inset).graphicsLayer {
        scaleX = 1f + (zoom - 1f) * progress.value
        scaleY = scaleX
    }.drawBehind {
        if (progress.value > 0f) {
            val edge = 2.dp.toPx()
            // Thin, square light falloff. No blur/render effect on Fire OS 6.
            val ring = Color(0xFFFFF5D9)
            fun rim(width: Float, opacity: Float) {
                val outset = width / 2f
                drawRect(
                    ring, Offset(-outset, -outset), Size(size.width + width, size.height + width),
                    alpha = opacity * progress.value, style = Stroke(width),
                )
            }
            rim(edge * 5, .04f)
            rim(edge * 3, .11f)
            rim(edge * 1.8f, .24f)
            rim(edge, 1f)
        }
    }
}
