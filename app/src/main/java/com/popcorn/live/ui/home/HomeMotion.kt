package com.popcorn.live.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.theme.PopcornMotion

internal val HomeGap = 10.dp

// Fractions partition the available area. All text, spacing and targets retain the theme density.
internal class HomeLayout(width: Dp, height: Dp, minimumHeading: Dp = 0.dp) {
    val inset = width * .0435f
    val columnGap = (width - inset * 2) * .022f
    val headerTop = height * .035f
    val headerHeight = (height * .072f).coerceAtMost(54.dp)
    val deckTop = height * .1215f
    val deckHeight = height * .6025f
    val headingHeight = (width * .0387f).coerceAtLeast(minimumHeading)
    val programmeHeight = width * .04f
    val stationsHeight = width * .0707f
    val peekTop = height * .737f
    val peekHeight = height * .176f
    val footerInset = height * .035f
    val bannerTop = height * .1795f
    val bannerHeight = height * .069f
    val shelfTop = height * .2745f
    val rowStep = height * .27555f
    val stripTop = height * .05814f
    val cardGap = width * .0135f
    val cardWidth = width * .2055f
    val cardHeight = height * .19022f
}

internal val LocalHomeLayout = staticCompositionLocalOf<HomeLayout> { error("Missing Home layout") }

internal fun homePreviewBounds(widthPx: Int, heightPx: Int, minimumHeadingPx: Float = 0f): Rect {
    val layout = HomeLayout(widthPx.dp, heightPx.dp, minimumHeadingPx.dp)
    val width = (widthPx - layout.inset.value * 2f) * .356f
    val top = (layout.deckTop + layout.headingHeight).value
    val bottom = (layout.deckTop + layout.deckHeight - layout.programmeHeight - layout.stationsHeight).value
    return Rect((widthPx - width) / 2f, top, (widthPx + width) / 2f, bottom)
}

internal enum class HomeLayer { Decks, Peek, Rows, Banner }

internal class HomeTravel(private val elapsed: State<Float>) {
    private val decksVisible = derivedStateOf { elapsed.value < 1f }
    private val rowsVisible = derivedStateOf { elapsed.value > 0f }

    fun layer(part: HomeLayer): Modifier {
        val home = part == HomeLayer.Decks || part == HomeLayer.Peek
        val visible = if (home) decksVisible else rowsVisible
        return Modifier.drawWithContent {
            if (visible.value) drawContent()
        }.graphicsLayer {
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = if (home) 1f - elapsed.value else elapsed.value
        }
    }
}

@Composable
internal fun reducedHomeMotion() = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f

@Composable
internal fun homeTween(millis: Int = PopcornMotion.CONTEXT_MILLIS) =
    tween<Float>(if (reducedHomeMotion()) 0 else millis, easing = PopcornMotion.Easing)

@Composable
internal fun rememberHomeTravel(open: Boolean): HomeTravel {
    val time = animateFloatAsState(if (open) 1f else 0f, homeTween(), label = "Home panels")
    return remember { HomeTravel(time) }
}
