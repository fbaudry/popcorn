package com.popcorn.live.ui.navigation

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer

internal const val SHELF_OPEN_MILLIS = 613
internal const val SHELF_CLOSE_MILLIS = 467
private val Unfold = CubicBezierEasing(.36f, .1f, .23f, 1f)
private val Fold = CubicBezierEasing(.35f, .03f, .35f, 1f)

// At zero, the first two columns fit inside the four miniatures on the source card.
// All positions are in window pixels, independent of the Fire TV density setting.
internal data class ShelfTransform(val x: Float, val y: Float, val scale: Float)

internal fun shelfTransform(source: Rect?, width: Float, height: Float): ShelfTransform {
    if (source == null || source.isEmpty || width <= 0f || height <= 0f ||
        source.left >= width || source.right <= 0f
    ) return ShelfTransform(width * .86f * .09f, height * .09f, .91f)
    val scale = (source.width * .41f / (width * .913f * .5f)).coerceIn(.01f, 1f)
    return ShelfTransform(
        source.left + source.width * .07f - width * .0435f * scale,
        source.top + source.height * .14f - width * (.159f + .336f * .02f) * scale,
        scale,
    )
}

// Leave a physical pixel under the moving edge for texture filtering.
internal fun ShelfTransform.opaqueArea(t: Float, width: Float, height: Float): Rect {
    val remaining = 1f - (t / .965f).coerceAtMost(1f)
    val ratio = 1f + (scale - 1f) * remaining
    val left = x * remaining
    val top = y * remaining
    return Rect(
        (left + 1f).coerceIn(0f, width), (top + 1f).coerceIn(0f, height),
        (left + width * ratio - 1f).coerceIn(0f, width), (top + height * ratio - 1f).coerceIn(0f, height),
    )
}

// Once the opaque lining covers Home, stop issuing the previous page's draw calls.
internal fun Modifier.behindShelf(clock: State<Float>, opening: Boolean): Modifier {
    val easing = if (opening) Unfold else Fold
    return graphicsLayer {
        alpha = if (easing.transform(clock.value.coerceIn(0f, 1f)) < .46f) 1f else 0f
    }
}

internal fun Modifier.shelfTransition(origin: Rect?, clock: State<Float>, opening: Boolean): Modifier {
    val easing = if (opening) Unfold else Fold
    return drawWithContent {
        val t = easing.transform(clock.value.coerceIn(0f, 1f))
        if (t > .001f && t < .999f) {
            val shade = Color(0xFF090B13).copy(alpha = (t / .46f).coerceAtMost(1f))
            val light = if (origin != null && t < .92f) {
                val intensity = .66f * (if (t <= .22f) t / .22f else (.92f - t) / .70f)
                fun tint(color: Color) = color.copy(alpha = color.alpha * intensity).compositeOver(shade)
                Brush.radialGradient(
                    0f to tint(Color(0xA3FFEBAE)), .32f to tint(Color(0x5CFFB657)), 1f to shade,
                    center = origin.center, radius = size.width * .41f * (.38f + 1.22f * t),
                )
            } else null
            // The opaque grid covers most of the window. Paint the four exposed strips
            // with one shader instead of blending a full-screen flash behind every card.
            fun band(x: Float, y: Float, w: Float, h: Float) {
                if (w <= 0f || h <= 0f) return
                if (light == null) drawRect(shade, Offset(x, y), Size(w, h))
                else drawRect(light, Offset(x, y), Size(w, h))
            }
            val w = size.width
            val h = size.height
            if (t <= .12f) band(0f, 0f, w, h)
            else {
                val area = shelfTransform(origin, w, h).opaqueArea(t, w, h)
                band(0f, 0f, w, area.top)
                band(0f, area.bottom, w, h - area.bottom)
                band(0f, area.top, area.left, area.height)
                band(area.right, area.top, w - area.right, area.height)
            }
        }
        drawContent()
    }.graphicsLayer {
        val t = easing.transform(clock.value.coerceIn(0f, 1f))
        val remaining = 1f - (t / .965f).coerceAtMost(1f)
        val start = shelfTransform(origin, size.width, size.height)
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = 1f + (start.scale - 1f) * remaining
        scaleY = scaleX
        translationX = start.x * remaining
        translationY = start.y * remaining
        alpha = (t / .12f).coerceAtMost(1f)
    }
}
