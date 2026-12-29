package com.popcorn.live.ui.startup

import kotlin.math.PI
import kotlin.math.sin

// At 60 fps in the 720 × 224 wordmark, both o's start at y=83 and the grain has a 16 px radius.
internal class RicochetFrame(frame: Float) {
    val grainX: Float
    val grainY: Float
    val grainDegrees: Float
    val secondOOffset = 8f * impact(frame - 17f)
    val firstOOffset = 7.25f * impact(frame - 41f)
    val bucketImpulse = impact(frame - 63f)

    init {
        when {
            frame < 17f -> {
                grainX = 544f + (17f - frame) * 9.21f
                grainY = 67f + (frame * frame - 17f * 17f) * .845f
                grainDegrees = 366f - 143f * (frame / 17f)
            }
            frame < 20f -> {
                grainX = 544f - 5f * (frame - 17f)
                grainY = 67f + secondOOffset
                grainDegrees = 223f - 3f * (frame - 17f)
            }
            frame < 41f -> {
                val t = (frame - 20f) / 21f
                grainX = 529f - 211f * t
                grainY = 72.8f - 5.8f * t - 449f * t * (1f - t)
                grainDegrees = 214f - 118f * t
            }
            frame < 44f -> {
                grainX = 318f - 3.3f * (frame - 41f)
                grainY = 67f + firstOOffset
                grainDegrees = 96f - 2.5f * (frame - 41f)
            }
            frame < 63f -> {
                val t = (frame - 44f) / 19f
                grainX = 308.1f - 203.1f * t
                grainY = 72.25f - 77.25f * t - 398f * t * (1f - t)
                grainDegrees = 88.5f - 97.5f * t
            }
            else -> {
                val t = ((frame - 63f) / 6f).coerceAtMost(1f)
                grainX = 105f - 12f * t
                grainY = -5f + 59f * t * (2f - t)
                grainDegrees = -9f - 36f * t
            }
        }
    }
}

private fun impact(t: Float): Float = when {
    t <= 0f || t >= 13f -> 0f
    t < 1.7f -> sin(t / 1.7f * PI / 2).toFloat()
    t < 6f -> 1f - 1.26f * smoothStep((t - 1.7f) / 4.3f)
    t < 10f -> -.26f + .317f * smoothStep((t - 6f) / 4f)
    else -> .057f * (1f - smoothStep((t - 10f) / 3f))
}

internal fun smoothStep(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
