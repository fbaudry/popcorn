package com.popcorn.live.ui.home

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

// Older Android TV renderers pay a high cost for nested alpha and clipped texture layers.
internal val compactHomeLayers = Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q

internal val HomeInset = 55.68.dp
internal val HomeGap = 13.31.dp
internal val CardWidth = 263.04.dp
internal val CardHeight = 136.96.dp
internal val CardGap = 17.28.dp
internal val RowStep = 198.4.dp
internal val StripTop = 41.86.dp
internal val ShelfTop = 197.63.dp
internal val DeckTop = 87.48.dp
internal val DeckHeight = 433.8.dp
internal val PeekTop = 534.29.dp
internal val HomeScroll = CubicBezierEasing(.19f, .83f, .30f, 1f)

internal fun homePreviewBounds(widthPx: Int, heightPx: Int): Rect {
    val width = widthPx * .913f * .356f
    val top = heightPx * .1215f + widthPx * .0387f
    val bottom = heightPx * .724f - widthPx * .1107f
    return Rect((widthPx - width) / 2f, top, (widthPx + width) / 2f, bottom)
}

internal enum class HomeLayer { Decks, Peek, Rows, Banner, Labels, Chrome }

private val TravelEase = CubicBezierEasing(.39f, 0f, .50f, 1f)

// Read progress in the render layer. Reversing midway traverses only the distance already covered.
internal class HomeTravel(
    private val elapsed: State<Float>,
    private val travelDistance: Dp = PeekTop + 58.62.dp - ShelfTop - StripTop,
) {
    private val decksVisible = derivedStateOf { elapsed.value < 1f }
    private val rowsVisible = derivedStateOf { elapsed.value > 0f }
    val decksAligned get() = !rowsVisible.value

    val guideShade: Float
        get() = ((TravelEase.transform(elapsed.value) - .62f) / .38f).coerceIn(0f, 1f)

    fun layer(part: HomeLayer) = Modifier.drawWithContent {
        val visible = when (part) {
            HomeLayer.Decks, HomeLayer.Peek, HomeLayer.Chrome -> decksVisible
            else -> rowsVisible
        }
        if (!visible.value) return@drawWithContent
        if (part == HomeLayer.Decks && rowsVisible.value) {
            // Moving headings must not cross the fixed logo and search actions.
            val bleed = HomeGap.toPx()
            clipRect(-bleed, -bleed, size.width + bleed, size.height + bleed) {
                this@drawWithContent.drawContent()
            }
        } else drawContent()
    }.graphicsLayer {
        val t = TravelEase.transform(elapsed.value)
        val distance = travelDistance.toPx()
        compositingStrategy = CompositingStrategy.ModulateAlpha
        when (part) {
            HomeLayer.Decks -> {
                translationY = -distance * t
                alpha = if (t <= .25f) 1f - .96f * t else .76f * ((.62f - t) / .37f).coerceAtLeast(0f)
            }
            HomeLayer.Peek -> {
                translationY = -distance * t
                alpha = (1f - t / .43f).coerceAtLeast(0f)
            }
            HomeLayer.Rows -> {
                translationY = distance * (1f - t)
                alpha = (t / .73f).coerceAtMost(1f)
            }
            HomeLayer.Chrome -> alpha = (1f - t / .43f).coerceAtLeast(0f)
            HomeLayer.Labels -> alpha = ((t - .16f) / .23f).coerceIn(0f, 1f)
            HomeLayer.Banner -> {
                alpha = ((t - .54f) / .46f).coerceIn(0f, 1f)
                translationY = .14f * distance * (1f - alpha)
            }
        }
    }
}

@Composable
internal fun reducedHomeMotion() = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f

@Composable
internal fun rememberHomeTravel(open: Boolean): HomeTravel {
    val target = if (open) 1f else 0f
    val reduced = reducedHomeMotion()
    // With animations disabled both the decks and their video mask must switch in the same frame.
    val time = remember(if (reduced) target else null) { Animatable(target) }
    if (!reduced) LaunchedEffect(open) {
        time.moveHomePanel(target, reduced = false)
    }
    return remember(time) { HomeTravel(time.asState()) }
}

// The guide is a separate catalog page. Share the shelf clock, including partial reversals.
internal suspend fun Animatable<Float, AnimationVector1D>.moveHomePanel(target: Float, reduced: Boolean) {
    if (reduced || value == target) snapTo(target)
    else animateTo(target, tween((555 * abs(target - value)).roundToInt(), easing = LinearEasing))
}
