package com.popcorn.live.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

internal object PopcornMotion {
    const val FOCUS_MILLIS = 120
    const val ARTWORK_FOCUS_SCALE = 1.02f
    const val CONTEXT_MILLIS = 115
    const val CONTROLS_MILLIS = 155
    const val CONTROLS_OFFSET_DP = 6

    val Easing = CubicBezierEasing(.2f, .75f, .25f, 1f)
}
