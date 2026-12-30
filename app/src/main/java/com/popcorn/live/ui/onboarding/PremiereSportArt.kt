package com.popcorn.live.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

// Original vector artwork from the mockup, in its 320 × 120 coordinate system.
private data class Illustration(
    val top: Color,
    val bottom: Color,
    val light: Color,
    val shade: Color,
    val x: Float,
    val y: Float,
    val angle: Float,
    val draw: DrawScope.(Brush) -> Unit,
)

private val artwork = listOf(
    Illustration(Color(0xFF071A35), Color(0xFF086261), Color(0xFFFFFFF8), Color(0xFF7D9BB2), 222f, 61f, 19f, DrawScope::football),
    Illustration(Color(0xFF481512), Color(0xFFC95B2B), Color(0xFFECFF57), Color(0xFF6E9923), 208f, 55f, -32f, DrawScope::tennis),
    Illustration(Color(0xFF0B2431), Color(0xFF148271), Color(0xFFE1B47D), Color(0xFF873D1D), 211f, 63f, -26f, DrawScope::rugby),
    Illustration(Color(0xFF250719), Color(0xFF9A2017), Color(0xFFFFCF9C), Color(0xFFED1907), 201f, 53f, -13f, DrawScope::formula),
    Illustration(Color(0xFF190E3A), Color(0xFF65439D), Color(0xFFFFCB5C), Color(0xFFD44012), 220f, 62f, 22f, DrawScope::basketball),
    Illustration(Color(0xFF334063), Color(0xFFCDDCEB), Color(0xFFFFCB49), Color(0xFFF76F2E), 194f, 51f, -12f, DrawScope::cycling),
)

private val dots by lazy {
    buildList {
        for (x in 1 until 320 step 3) for (y in 1 until 120 step 3) add(Offset(x.toFloat(), y.toFloat()))
    }
}

private val field = premierePath("M46 130 106-10M73 130 133-10M100 130 160-10")
private val track = premierePath("M0 50Q95 9 166 53T320 29M0 90Q105 28 158 85T320 54")

@Composable
internal fun PremiereSportArt(sport: Int) {
    Image(LocalIllustrations.current.sports[sport].value, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

// Cache the fixed vector backdrop at its largest TV size. Focus animation only transforms a bitmap.
internal fun sportBitmap(sport: Int): ImageBitmap {
    val art = artwork[sport]
    val ground = Brush.linearGradient(listOf(art.top, art.bottom), end = Offset(304f, 36f))
    val light = Brush.radialGradient(listOf(art.light, art.shade), Offset(-4f, -36f), 114f)
    val pixels = ImageBitmap(608, 228)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(pixels), Size(608f, 228f)) {
        val zoom = maxOf(size.width / 320f, size.height / 120f)
        translate(center.x - 160f * zoom, center.y - 60f * zoom) {
            scale(zoom, pivot = Offset.Zero) {
                drawRect(ground, size = Size(320f, 120f))
                drawPath(field, Color(0x2EFFFFFF), style = Stroke(1.6f))
                drawCircle(Color(0x2EFFFFFF), 108f, Offset(193f, 57f), style = Stroke(1.6f))
                if (sport == 3) drawPath(track, Color(0xB3F8975B), style = Stroke(2f))
                translate(art.x, art.y) {
                    rotate(art.angle, pivot = Offset.Zero) { art.draw(this, light) }
                }
                drawPoints(dots, PointMode.Points, Color(0x38FFFFFF), 1.2f, StrokeCap.Round)
            }
        }
    }
    pixels.prepareToDraw()
    return pixels
}

private val panels = premierePath(
    "M-9-28 15-12 8 15-21 17-31-10Z M-1-68l35 5-7 11-27 4z M57-22l13 6 1 24-16 7-14-19Z " +
        "M18 48l19-15 17 10-19 19-25 8Z M-53 24l21 12 3 26-21-9-17-24Z M-67-28l16-18 17 3-5 24-20 7Z",
)
private val seams = premierePath(
    "M-10-28 0-48M15-12 41-4M8 15l10 33M-21 17l-11 19M-31-10l-8-9M27-52 57-22M55 15 37 33M10 70-29 62M-53 24l-6-36M-34-43-1-68",
)

private fun DrawScope.football(light: Brush) {
    val ink = Color(0xFF101D2E)
    drawCircle(light, 73f, Offset.Zero)
    drawPath(panels, ink)
    drawPath(panels, ink, style = Stroke(2.2f))
    drawPath(seams, ink, style = Stroke(2.2f))
}

private val speed = premierePath("M-175-23H-24M-144 5H-36M-191 26H-35")
private val band = premierePath("M-31-50C27-38 27 38-31 50 M23-54C59-35 59 35 23 54")

private fun DrawScope.tennis(light: Brush) {
    drawPath(speed, Color(0x6BDBFFD7), style = Stroke(1.5f))
    drawCircle(light, 60f, Offset.Zero)
    drawPath(band, Color(0xFFFEFBDA), style = Stroke(5f))
}

private val stripes = premierePath("M-60-44Q-85 0-60 44M60-44Q85 0 60 44")
private val laces = premierePath("M-40-18h80M-31-26v17m12-17v17m12-17v17m13-17v17m12-17v17m13-17v17")

private fun DrawScope.rugby(light: Brush) {
    scale(101f / 73, 55f / 73, Offset.Zero) { drawCircle(light, 73f, Offset.Zero) }
    drawPath(stripes, Color(0xFFFFF4E2), style = Stroke(12f))
    drawPath(laces, Color(0xFFEFEADA), style = Stroke(4f))
}

private val car = premierePath(
    "M-110-4V-34h-15v-5h50v6h-26v20h63l19-14h26l19 13 88 12v8L32 10 5 18h-84l-8-9h-22",
)
private val cockpit = premierePath("M-31-11Q-8-37 12-10v18h-43")
private val chassis = premierePath("M-120 12H70L150 26")

private fun DrawScope.formula(light: Brush) {
    val rubber = Color(0xFF121522)
    drawPath(chassis, Color(0xFFFFF9EE), style = Stroke(7f))
    drawRoundRect(rubber, Offset(-111f, -25f), Size(57f, 51f), CornerRadius(8f))
    drawRoundRect(rubber, Offset(50f, -22f), Size(42f, 43f), CornerRadius(6f))
    drawPath(car, light)
    drawPath(cockpit, Color(0xFF270E1E))
    drawLine(Color(0xFFFFF4AC), Offset(7f, 1f), Offset(89f, 1f), 3f)
    drawRoundRect(Color(0xFFE52C18), Offset(91f, -31f), Size(14f, 62f), CornerRadius(3f))
}

private val grooves = premierePath("M-72 0H72M0-72V72M-55-48C-8-22-8 22-55 48M55-48C8-22 8 22 55 48")

private fun DrawScope.basketball(light: Brush) {
    drawCircle(light, 73f, Offset.Zero)
    drawPath(grooves, Color(0xFF411924), style = Stroke(4f))
}

private val cycle = premierePath("M-42 27-9-5 11 27-42 27M11 27 37-6-9-5M47 27 31-20h8")
private val legs = premierePath("M-13-8-30 8-8 19M-11-8 12 0 6 27")
private val rider = premierePath("M-11-8-9-20 4-28 16-25 25-11 38-18")
private val jersey = premierePath("M-15-9Q-19-23 5-28")

@Suppress("UNUSED_PARAMETER")
private fun DrawScope.cycling(light: Brush) {
    val ink = Color(0xFF14182B)
    drawCircle(Color(0xFF11192F), 29f, Offset(-42f, 27f), style = Stroke(4f))
    drawCircle(Color(0xFF11192F), 29f, Offset(47f, 27f), style = Stroke(4f))
    drawCircle(Color(0xFF1E2133), 11f, Offset(19f, -35f))
    fun line(path: Path, color: Color, width: Float) {
        drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    line(cycle, Color(0xFFEF9A3E), 4f)
    line(legs, ink, 9f)
    line(rider, ink, 8f)
    line(jersey, Color(0xFFFFBF3B), 16f)
}
