package com.popcorn.live.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

internal object PopcornMotion {
    const val FOCUS_MILLIS = 120
    const val ARTWORK_FOCUS_SCALE = 1.045f
    const val TAB_MILLIS = 135
    const val PANORAMA_MILLIS = 220
    const val MOVIE_OPEN_MILLIS = 320
    const val PLAYER_OPEN_MILLIS = 300
    const val FAVORITE_MILLIS = 250
    const val PROFILE_MILLIS = 450
    const val CONTEXT_MILLIS = 115
    const val CONTROLS_MILLIS = 155
    const val CONTROLS_OFFSET_DP = 6

    val Easing = CubicBezierEasing(.22f, .76f, .24f, 1f)
}
