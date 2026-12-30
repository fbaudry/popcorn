package com.popcorn.live.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val CollectionRise = CubicBezierEasing(.24f, .62f, .22f, 1f)
private val CollectionGlide = CubicBezierEasing(.2f, .8f, .23f, 1f)
private val CollectionScroll = CubicBezierEasing(.19f, .83f, .3f, 1f)

// Allocate the animators only after a tile has actually received focus.
internal class MovieTileFocus {
    val scale = Animatable(1f)
    val halo = Animatable(0f)
    val drift = Animatable(1f)

    suspend fun update(focused: Boolean) = coroutineScope {
        launch {
            scale.animateTo(
                if (focused) 1.051f else 1f,
                if (focused) tween(385, easing = CollectionRise) else tween(308, easing = CollectionGlide),
            )
        }
        launch { halo.animateTo(if (focused) 1f else 0f, tween(if (focused) 280 else 245, easing = CollectionGlide)) }
        drift.animateTo(if (focused) 1.023f else 1f, tween(520, easing = CollectionGlide))
    }
}

internal class MovieCollectionMotion(top: Int) {
    private val scroll = Animatable(top.toFloat())
    private var previous by mutableIntStateOf(top)
    val preview = Animatable(1f)

    // Keep at most one departing row while it crosses the clipping edge.
    fun departingRow(top: Int) = previous.coerceIn(top - 1, top + 1)
    fun offset(top: Int) = (top - scroll.value).coerceIn(-1f, 1f)

    suspend fun move(top: Int, immediate: Boolean) {
        val fast = scroll.value != previous.toFloat()
        if (immediate || abs(top - scroll.value) > 2f) scroll.snapTo(top.toFloat())
        else if (scroll.value != top.toFloat()) {
            scroll.animateTo(top.toFloat(), tween(if (fast) 146 else 290, easing = CollectionScroll))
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
    LaunchedEffect(top) { motion.move(top, reduced || toolsFocused) }
    LaunchedEffect(options) {
        if (toolsFocused && !reduced) {
            motion.preview.snapTo(0f)
            motion.preview.animateTo(1f, tween(205, easing = CollectionGlide))
        }
    }
    return motion
}
