package com.popcorn.live.ui.onboarding

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal val PremiereGold = Color(0xFFFFDF9D)
internal val PremiereInk = Color(0xFFFAF9FC)
internal val PremiereSoft = Color(0xFFC9CBD6)
internal val PremiereEase = CubicBezierEasing(.2f, .76f, .22f, 1f)

@Composable
internal fun PremiereText(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    color: Color = PremiereInk,
    weight: FontWeight = FontWeight.SemiBold,
    tracking: Float = -.025f,
    height: Float = 1.14f,
    lines: Int = 1,
    minSize: Float = size,
    shadow: Shadow? = null,
) {
    BasicText(
        text, modifier,
        style = TextStyle(
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily, fontSize = size.sp,
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            color = color, fontWeight = weight, letterSpacing = tracking.em, lineHeight = height.em,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            shadow = shadow,
        ),
        autoSize = if (minSize < size) TextAutoSize.StepBased(minSize.sp, size.sp, .5.sp) else null,
        maxLines = lines, overflow = TextOverflow.Ellipsis,
    )
}

internal class PremiereControls(val focused: String, val onAction: (String) -> Unit)

internal enum class PremiereStyle { Tile, Primary, Quiet, Flat, Small, Secondary, Station, Slider }

private fun DrawScope.ring(color: Color, width: Float, inset: Float = width / 2) {
    drawRect(
        color, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset),
        style = Stroke(width),
    )
}

// Concentric strokes keep the halo cheap on TV hardware without a blur layer per tile.
private fun DrawScope.highlight(style: PremiereStyle, picked: Boolean, focus: Float) {
    val primary = style == PremiereStyle.Primary
    val station = style == PremiereStyle.Station
    if (style == PremiereStyle.Slider) {
        if (focus > 0) ring(Color(0xFFFFEDC9).copy(alpha = focus), 2.dp.toPx())
        return
    }
    if (focus > 0) {
        val spread = (if (primary) 23.dp else 15.dp).toPx()
        for (i in 1..8) {
            val opacity = (9 - i) / 8f
            ring(PremiereGold.copy(alpha = focus * opacity * opacity * .24f), spread / 8, -spread * (i - .5f) / 8)
        }
        if (primary) {
            ring(PremiereGold.copy(alpha = focus), 5.25.dp.toPx(), -2.625.dp.toPx())
            ring(Color(0xFF16100B).copy(alpha = focus), 3.45.dp.toPx(), -1.725.dp.toPx())
        } else if (station) {
            ring(Color(0xFFFBD48A).copy(alpha = focus), 3.84.dp.toPx(), -1.92.dp.toPx())
        }
    }
    val start = when {
        station && picked -> Color(0xFFF3C779)
        picked -> PremiereGold
        style == PremiereStyle.Flat || style == PremiereStyle.Quiet -> Color.Transparent
        else -> Color(0x2EFFFFFF)
    }
    val end = when {
        primary -> Color(0xFFFFF3CE)
        station -> Color.White
        picked -> Color(0xFFFFFCF4)
        else -> Color(0xFFFFF9EC)
    }
    val width = when {
        station -> if (picked) 3.33f else 1 + 2.2f * focus
        picked -> 2.94f
        primary -> 1 + .54f * focus
        else -> 1 + 1.3f * focus
    }
    ring(lerp(start, end, focus), width.dp.toPx())
}

@Composable
internal fun PremiereControls.Frame(
    command: String,
    modifier: Modifier = Modifier,
    style: PremiereStyle = PremiereStyle.Tile,
    picked: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val hot = command == focused
    val focus = animateFloatAsState(if (hot) 1f else 0f, tween(310, easing = PremiereEase), label = "focus")
    val zoom = when (style) {
        PremiereStyle.Primary -> .021f
        PremiereStyle.Slider -> 0f
        else -> .034f
    }
    Box(
        modifier.zIndex(if (hot) 1f else 0f)
            .premiereTarget(command, onAction)
            .semantics { if (picked != null) selected = picked }
            .graphicsLayer { scaleX = 1f + zoom * focus.value; scaleY = scaleX }
            .drawWithContent {
                if (style == PremiereStyle.Flat || style == PremiereStyle.Quiet) {
                    drawRect(Color.White.copy(alpha = .07f * focus.value))
                }
                drawContent()
                highlight(style, picked == true, focus.value)
            },
        contentAlignment = Alignment.Center, content = content,
    )
}

// CSS measures an angle clockwise from the top of the rectangle.
internal fun Size.linearGradient(degrees: Double, vararg colors: Pair<Float, Color>): Brush {
    val angle = Math.toRadians(degrees)
    val direction = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
    val radius = (abs(width * direction.x) + abs(height * direction.y)) / 2
    val center = Offset(width / 2, height / 2)
    return Brush.linearGradient(*colors, start = center - direction * radius, end = center + direction * radius)
}

private val actionGold = Modifier.drawWithCache {
    val gradient = size.linearGradient(
        105.0, 0f to Color(0xFFFFDFA0), .52f to Color(0xFFFFF0C8), 1f to Color(0xFFFFDA88),
    )
    onDrawBehind { drawRect(gradient) }
}

@Composable
internal fun PremiereControls.Action(
    command: String,
    label: String,
    style: PremiereStyle,
    modifier: Modifier = Modifier,
    leading: String? = null,
    trailing: String? = null,
    picked: Boolean? = null,
) {
    val primary = style == PremiereStyle.Primary
    val quiet = style == PremiereStyle.Quiet
    val flat = style == PremiereStyle.Flat
    val small = style == PremiereStyle.Small
    val size = when {
        quiet -> 17.4f
        small -> 18.3f
        else -> 21.38f
    }
    val color = when {
        primary -> Color(0xFF24190E)
        quiet || flat -> if (command == focused) Color.White else Color(0xFFD8D8E1)
        else -> PremiereInk
    }
    val height = if (quiet || flat || small) 48.dp else 58.24.dp
    val padding = when {
        small || command == "skip" -> 12.8.dp
        quiet || flat -> 14.6.dp
        else -> 24.32.dp
    }
    Frame(command, modifier.height(height), style, picked) {
        val background = when {
            primary -> actionGold
            flat || quiet -> Modifier
            else -> Modifier.background(Color(0x12FFFFFF))
        }
        Box(Modifier.matchParentSize().then(background))
        Row(
            Modifier.height(height).padding(horizontal = padding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (primary) 21.12.dp else 10.5.dp),
        ) {
            if (leading != null) PremiereIcon(leading, (size * 1.19f).dp, color)
            PremiereText(
                label, size, Modifier.weight(1f, fill = false), color,
                weight = when {
                    primary -> FontWeight.Bold
                    flat -> FontWeight.Medium
                    else -> FontWeight.SemiBold
                },
            )
            if (trailing != null) {
                val nudge = animateFloatAsState(
                    if (primary && command == focused) 2.82f else 0f,
                    tween(350, easing = PremiereEase), label = "arrow",
                )
                PremiereIcon(trailing, (size * 1.19f).dp, color, modifier = Modifier.graphicsLayer {
                    translationX = nudge.value.dp.toPx()
                })
            }
        }
    }
}
