package com.popcorn.live.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.theme.Accent

// Kept for the version selector, which shares the same theme accent.
internal val CinemaGold = Accent

/** Draw outside the target. Artwork may animate independently inside its clipped frame. */
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun Modifier.cinemaTileFocus(
    focused: Boolean,
    inset: Dp = 6.dp,
    zoom: Float = 1f,
): Modifier = padding(inset).drawBehind {
    if (focused) {
        val edge = 2.dp.toPx()
        fun rim(width: Float, opacity: Float) {
            val outset = width / 2f
            drawRect(
                Accent, Offset(-outset, -outset), Size(size.width + width, size.height + width),
                alpha = opacity, style = Stroke(width),
            )
        }
        // A soft edge without a blur pass on older Fire TV devices.
        rim(edge * 3, .08f)
        rim(edge * 2, .14f)
        rim(edge, 1f)
    }
}
