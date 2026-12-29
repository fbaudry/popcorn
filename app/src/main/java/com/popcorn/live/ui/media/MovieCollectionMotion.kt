package com.popcorn.live.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.popcorn.live.ui.theme.PopcornMotion
import kotlin.math.abs

// Only artwork moves. The border, text, click target and detail origin stay put.
@Composable
internal fun Modifier.movieArtworkFocus(focused: Boolean, reduced: Boolean): Modifier {
    if (reduced) return this
    val scale = animateFloatAsState(
        if (focused) PopcornMotion.ARTWORK_FOCUS_SCALE else 1f,
        tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing),
        label = "Movie artwork",
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

internal class MovieCollectionMotion(top: Int) {
    private val scroll = Animatable(top.toFloat())
    private var previous by mutableIntStateOf(top)
    val preview = Animatable(1f)

    // Keep at most one departing row while it crosses the clipping edge.
    fun departingRow(top: Int) = previous.coerceIn(top - 1, top + 1)
    fun offset(top: Int) = (top - scroll.value).coerceIn(-1f, 1f)

    suspend fun move(top: Int, immediate: Boolean) {
        if (immediate || abs(top - scroll.value) > 2f) scroll.snapTo(top.toFloat())
        else if (scroll.value != top.toFloat()) {
            scroll.animateTo(top.toFloat(), tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing))
        }
        previous = top
    }
}

@Composable
internal fun rememberMovieCollectionMotion(
    top: Int,
    options: MediaBrowseOptions,
    toolsFocused: Boolean,
    reduced: Boolean,
): MovieCollectionMotion {
    val motion = remember { MovieCollectionMotion(top) }
    LaunchedEffect(top, reduced) { motion.move(top, reduced || toolsFocused) }
    LaunchedEffect(options, reduced) {
        if (reduced) motion.preview.snapTo(1f)
        else if (toolsFocused) {
            motion.preview.snapTo(0f)
            motion.preview.animateTo(1f, tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing))
        }
    }
    return motion
}
