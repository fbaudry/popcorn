package com.popcorn.live.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle

// The notches cut through the whole surface, including the artwork and the focus outline.
internal fun Modifier.cinemaTicket(
    separator: Float,
    notch: Dp,
    outline: Color,
    perforation: Color,
    focused: Boolean = false,
) = drawWithCache {
    val split = size.width * separator
    val radius = notch.toPx()
    fun silhouette(padding: Float): Path {
        val bounds = Rect(-padding, -padding, size.width + padding, size.height + padding)
        val ticket = Path().apply { addRoundRect(RoundRect(bounds, CornerRadius(16.dp.toPx() + padding))) }
        val cuts = Path().apply {
            addOval(Rect(Offset(split, bounds.top), radius))
            addOval(Rect(Offset(split, bounds.bottom), radius))
        }
        return Path.combine(PathOperation.Difference, ticket, cuts)
    }
    val edge = silhouette(0f)
    val ring = if (focused) silhouette(CinemaStyle.FocusPadding.toPx() - 1.dp.toPx()) else null
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
    val inset = radius + 4.dp.toPx()
    onDrawWithContent {
        clipPath(edge) { this@onDrawWithContent.drawContent() }
        drawPath(edge, outline, style = Stroke(1.dp.toPx()))
        drawLine(
            perforation, Offset(split, inset), Offset(split, size.height - inset),
            strokeWidth = 1.dp.toPx(), pathEffect = dash,
        )
        if (ring != null) drawPath(ring, CinemaFocus, style = Stroke(2.dp.toPx()))
    }
}
