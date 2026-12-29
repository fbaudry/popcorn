package com.popcorn.live.ui.live

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale

internal fun Modifier.channelCardBackground(palette: ChannelPalette) = drawWithCache {
    val width = size.width
    val height = size.height
    val clear = Color.Transparent
    val tricolor = palette.motif == ChannelMotif.Tricolor
    val base = if (tricolor) {
        Brush.linearGradient(0f to Color(0xFF112659), .58f to Color(0xFF19172C), 1f to Color(0xFF4B152E))
    } else {
        Brush.linearGradient(listOf(palette.tone, Color(0xFF151721)))
    }
    val origin = if (tricolor) Offset(width * .05f, 0f) else Offset(width * .36f, -height * .12f)
    val glow = Brush.radialGradient(listOf(palette.light, clear), origin, height * 1.04f)
    val right = Offset(width * .98f, height * .06f)
    val red = if (tricolor) Brush.radialGradient(listOf(palette.tone, clear), right, height) else null
    val centerShade = when (palette.motif) {
        ChannelMotif.Diagonal -> Brush.radialGradient(
            listOf(Color(0xAF140906), clear), Offset(width * .5f, height * .33f), height * .76f,
        )
        ChannelMotif.Circles -> Brush.radialGradient(
            listOf(Color(0x66080717), clear), Offset(width * .49f, height * .38f), height * .59f,
        )
        else -> null
    }
    val reflection = when (palette.motif) {
        ChannelMotif.Tricolor -> Brush.linearGradient(
            .20f to clear, .203f to Color(0x2097BBFF), .36f to Color(0x068BA5FE), .363f to clear,
            .69f to clear, .694f to Color(0x17FF9EB3), .85f to Color(0x22FF626B), .853f to clear,
            end = Offset(width * .41f, height * 1.78f),
        )
        ChannelMotif.Circles -> Brush.radialGradient(
            .24f to clear, .243f to Color(0x15FFC7DA), .47f to clear, .473f to Color(0x19FFDDED), .68f to clear,
            center = Offset(width * .79f, height * .6f), radius = width * .85f,
        )
        ChannelMotif.Diagonal -> Brush.linearGradient(
            0f to Color(0x20FFC18D), .24f to clear, .243f to Color(0x20FFC18D), .37f to clear,
            .69f to clear, .693f to Color(0x1AFFAC69), .74f to clear, .743f to Color(0x26FFB278), .98f to clear,
            end = Offset(width * .96f, height * 1.2f),
        )
        ChannelMotif.Chevron -> Brush.sweepGradient(
            .614f to clear, .617f to Color(0x1CFFE2D7), .675f to clear,
            .825f to clear, .883f to Color(0x20FFF6E7), .886f to clear,
            center = Offset(width * .5f, height * 1.05f),
        )
        ChannelMotif.Light -> Brush.linearGradient(
            .26f to clear, .265f to Color(0x0CFFFFFF), .45f to clear, .70f to Color(0x0EFFFFFF), .704f to clear,
            end = Offset(width * .9f, height * 1.55f),
        )
    }
    val shade = Brush.verticalGradient(.36f to clear, .72f to Color(0x880C0E15), 1f to Color(0xED080B11))
    val stretch = (width * (if (tricolor) .64f else .72f) / height).coerceAtLeast(1f)
    onDrawBehind {
        drawRect(base)
        scale(stretch, 1f, origin) { drawRect(glow) }
        if (red != null) scale(stretch, 1f, right) { drawRect(red) }
        drawRect(reflection)
        if (centerShade != null) scale(stretch, 1f, center) { drawRect(centerShade) }
        drawRect(shade)
    }
}
