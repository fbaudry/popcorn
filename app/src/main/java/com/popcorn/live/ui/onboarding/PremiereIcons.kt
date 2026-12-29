package com.popcorn.live.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

internal fun premierePath(data: String): Path = PathParser().parsePathString(data).toPath()

@Composable
internal fun PremiereIcon(
    name: String,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    val path = remember(name) { premierePath(iconPaths.getValue(name)) }
    Canvas(modifier.size(size)) {
        scale(this.size.minDimension / 24f, pivot = Offset.Zero) {
            if (filled) drawPath(path, color)
            drawPath(path, color, style = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// 24 × 24 viewBox from the approved first-session mockup.
private val iconPaths = mapOf(
    "right" to "M5 12h14m-6-6 6 6-6 6",
    "back" to "M9 5 3 11l6 6M3 11h11a6 6 0 0 1 6 6v2",
    "next" to "m9 6 6 6-6 6",
    "down" to "m6 9 6 6 6-6",
    "skip" to "M5 5v14l11-7zM19 5v14",
    "cross" to "m6 6 12 12M18 6 6 18",
    "check" to "m4 13 5 5L20 6",
    "clock" to "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0M12 6v6l4 2",
    "pen" to "m4 16 12-12a2.8 2.8 0 0 1 4 4L8 20l-5 1zM14 6l4 4",
    "heart" to "M20 5.2c-2.6-2.4-6.1-1.6-8 1.2C10 3.6 6.6 2.8 4 5.2 1 8 1.7 12 5 15l7 6 7-6c3.3-3 4-7 1-9.8Z",
    "star" to "m12 2 3.1 6.3L22 9.4l-5 4.9 1.2 7L12 18l-6.2 3.3 1.2-7-5-4.9 6.9-1.1Z",
    "spark" to "m10 3 2.1 7L19 12l-6.9 2L10 21l-2.1-7L1 12l6.9-2Z M19 2v5m-2.5-2.5h5 M19 17v4m-2-2h4",
    "tv" to "M4 5h16q2 0 2 2v10q0 2-2 2H4q-2 0-2-2V7q0-2 2-2M9 22h6",
    "series" to "M3 9h18v12H3Z M6 5h12M9 2h6m-2 10 4 3-4 3Z",
    "trophy" to "M6 3h12v5a6 6 0 0 1-12 0ZM6 5H2v1q0 5 5.5 5.5M18 5h4v1q0 5-5.5 5.5M12 14v6m-5 1h10",
    "cinema" to "M3 9h18v12H3ZM3 9 2 5l18-3 1 4-18 3m4-4 3 3m3-4 3 3",
    "globe" to "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0M2 12h20M12 2q-9 10 0 20 9-10 0-20Z",
    "kite" to "m2 8 6-6 13 1 1 13-6 6ZM8 2l8 20M2 8l20 8",
    "smile" to "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0M8 14q4 6 8 0M8 9h.1M16 9h.1",
    "note" to "M9 17V5l12-3v13M3 18a3 2.5 0 1 0 6 0 3 2.5 0 1 0-6 0M15 16a3 2.5 0 1 0 6 0 3 2.5 0 1 0-6 0",
    "more" to "M12 4v16M4 12h16",
    "hide" to "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0M5 5l14 14",
    "refresh" to "m21 4-1 6-6-1M3 20l1-6 6 1M4 8a9 9 0 0 1 16 2M4 14a9 9 0 0 0 16 2",
    "eye" to "M2 12q10-16 20 0-10 16-20 0m7 0a3 3 0 1 0 6 0 3 3 0 1 0-6 0",
    "info" to "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0M12 11v6M12 7h.1",
    "arrows" to "M2 12h20M12 2v20M9 5l3-3 3 3M5 9l-3 3 3 3m14-6 3 3-3 3M9 19l3 3 3-3",
    "sound" to "M3 9h5l5-4v14l-5-4H3ZM16 9q3 3 0 6M19 6q6 6 0 12",
    "sliders" to "M3 7h4m4 0h10M3 17h10m4 0h4M7 7a2 2 0 1 0 4 0 2 2 0 1 0-4 0m6 10a2 2 0 1 0 4 0 2 2 0 1 0-4 0",
    "drop" to "M21 5H9l-7 7 7 7h12Zm-9 5 4 4m0-4-4 4",
    "less" to "M4 12h16",
)
