package com.popcorn.live.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import coil3.compose.AsyncImage
import com.popcorn.live.R
import kotlin.random.Random

// Share the four original illustrations between tiles, backdrop and ticket for this session only.
internal val LocalIllustrations = staticCompositionLocalOf { PremiereIllustrations() }

internal class PremiereIllustrations {
    val sports = List(6) { index -> lazy { sportBitmap(index) } }
    private val images = List(4) { i ->
        lazy {
            val bitmap = ImageBitmap(544, 306)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(640f, 360f)) {
                scale(.85f, pivot = Offset.Zero) {
                    when (i) {
                        0 -> paris()
                        1 -> orbit()
                        2 -> canyon()
                        else -> alpineLake()
                    }
                }
            }
            bitmap
        }
    }

    operator fun get(theme: Int) = images[theme - 2].value
}

@Composable
internal fun PremiereDecor(theme: Int, modifier: Modifier) {
    if (theme in 2..5) {
        Image(LocalIllustrations.current[theme], null, modifier, contentScale = ContentScale.Crop)
    } else {
        val art = if (theme == 1) R.drawable.startup_sunset else R.drawable.connection_cinema
        AsyncImage(art, null, modifier, contentScale = ContentScale.Crop)
    }
}

private fun DrawScope.sky(vararg colors: Long) =
    drawRect(Brush.verticalGradient(colors.map { Color(it) }))

private fun DrawScope.silhouette(color: Long, vararg points: Int) {
    val path = Path().apply {
        moveTo(points[0].toFloat(), points[1].toFloat())
        for (i in 2 until points.size step 2) lineTo(points[i].toFloat(), points[i + 1].toFloat())
        close()
    }
    drawPath(path, Color(color))
}

private fun DrawScope.paris() {
    sky(0xFF344673, 0xFFA8A1BC, 0xFFFFD1AE, 0xFF475880)
    val random = Random(21)
    drawCircle(Color(0xFFFFEBCD), 28f, Offset(253f, 192f))
    for (i in 0..53) {
        val x = i * 12f
        val h = random.nextInt(8, 41).toFloat()
        drawRect(Color(0xFF50506B), Offset(x, 250f - h), Size(13f, h))
        drawRect(Color(0xFFFFE9AE), Offset(x + 2, 255f - h), Size(4f, 3f))
    }
    val steel = Color(0xFF252841)
    val apex = Offset(373f, 51f)
    for (side in listOf(-1f, 1f)) {
        val leg = Path().apply {
            moveTo(apex.x, apex.y)
            quadraticTo(373f, 190f, 373f + side * 58f, 248f)
            lineTo(373f + side * 38f, 248f)
            quadraticTo(373f, 201f, 373f - side * 3f, 83f)
            close()
        }
        drawPath(leg, steel)
    }
    drawLine(steel, apex, Offset(373f, 101f), 4f)
    for ((y, half) in listOf(83f to 6f, 165f to 19f, 206f to 38f)) {
        drawRect(steel, Offset(373f - half, y), Size(half * 2f, 7f))
    }
    drawRect(steel, Offset(0f, 244f), Size(640f, 9f))
    repeat(80) {
        val at = Offset(125f + random.nextFloat() * 260f, 255f + random.nextFloat() * 86f)
        drawLine(Color(0x66FFD69E), at, at + Offset(random.nextFloat() * 32f, 0f), 2f)
    }
}

private fun DrawScope.orbit() {
    sky(0xFF03040C, 0xFF0D1D33)
    val random = Random(317)
    repeat(110) {
        drawCircle(Color(0x88DAF4FF), random.nextFloat() * 1.4f, Offset(random.nextFloat() * 640, random.nextFloat() * 200))
    }
    val planet = Offset(487f, 1050f)
    val atmosphere = Brush.radialGradient(
        .72f to Color(0xFF071125), .94f to Color(0xFF263B49), .974f to Color(0xFF4F798F),
        .98f to Color(0xFFFFDB93), .982f to Color(0xFF557F8B), 1f to Color.Transparent,
        center = planet, radius = 990f,
    )
    drawCircle(atmosphere, 990f, planet)
    repeat(43) {
        val city = Offset(random.nextFloat() * 640, 113f + random.nextFloat() * 220)
        repeat(45) {
            val r = random.nextFloat()
            val lamp = city + Offset(random.nextFloat() - .5f, (random.nextFloat() - .5f) * .52f) * (r * 224)
            if ((lamp - planet).getDistance() < 959) {
                drawCircle(Color(0x9EFFB743), random.nextFloat() * 2f, lamp)
            }
        }
        if ((city - planet).getDistance() < 944) {
            drawCircle(Brush.radialGradient(listOf(Color(0xBBFFB43F), Color.Transparent), city, 26f), 26f, city)
            drawCircle(Color(0xFFFFECAB), 2.2f, city)
        }
    }
}

private fun DrawScope.canyon() {
    sky(0xFF2386BC, 0xFFFFD9AD, 0xFFAD4430)
    drawCircle(Color(0xFFFFEFBB), 37f, Offset(481f, 175f))
    silhouette(0xFFC6684A, 0,162, 116,145, 132,191, 181,208, 244,202, 249,145, 264,142, 269,184,
        330,198, 396,184, 412,123, 435,123, 448,198, 640,176, 640,253, 0,256)
    silhouette(0xFFE18C50, 0,238, 230,217, 636,229, 640,250, 282,244, 337,258, 0,301)
    silhouette(0xFF933C30, 0,86, 44,89, 72,159, 126,178, 166,157, 176,102, 214,100, 222,136,
        229,126, 234,167, 257,196, 317,221, 130,247, 0,291)
    silhouette(0xFFF78D4C, 176,103, 199,100, 193,164, 220,204, 139,209, 166,155)
    silhouette(0xFF5C2630, 640,56, 588,65, 557,157, 518,169, 490,205, 379,249, 640,325)
    silhouette(0xFFBB5135, 588,65, 607,60, 587,166, 609,225, 490,205, 518,169, 557,157)
    silhouette(0xFF492236, 0,265, 160,259, 277,312, 523,274, 640,270, 640,360, 0,360)
}

private fun DrawScope.alpineLake() {
    sky(0xFF86B5CC, 0xFFE2E3DB, 0xFF3B8A94, 0xFF123946)
    silhouette(0xFF657D90, 0,128, 112,150, 236,62, 268,87, 292,75, 384,144, 435,112,
        560,178, 640,166, 640,224, 0,224)
    silhouette(0xFFFDF3E4, 101,157, 236,62, 268,87, 292,75, 384,144, 310,116, 333,151,
        260,109, 217,141, 230,92, 178,133, 186,114)
    silhouette(0xFF456C72, 0,122, 91,177, 174,154, 299,216, 428,165, 540,113, 640,87, 640,227, 0,227)
    silhouette(0xFF2D5058, 640,35, 554,128, 459,166, 356,230, 640,265)
    silhouette(0x6659949A, 0,228, 236,331, 268,291, 292,310, 390,234, 350,228)
    val random = Random(63)
    repeat(180) {
        val x = random.nextInt(640).toFloat()
        if (x < 165 || x > 403) {
            val slope = if (x < 165) 165 - x else x - 403
            val h = random.nextFloat() * slope * .72f + 32f
            val base = 236f + slope * .16f
            drawLine(Color(0xFF0E3035), Offset(x, base), Offset(x, base - h * .8f), 2f)
            silhouette(0xFF123A40, (x - h * .14f).toInt(), base.toInt(), x.toInt(), (base - h).toInt(),
                (x + h * .14f).toInt(), base.toInt())
        }
    }
    drawRect(Color(0xFF342729), Offset(359f, 215f), Size(112f, 37f))
    silhouette(0xFFA66242, 342,217, 370,192, 457,194, 488,217)
    repeat(5) { drawRect(Color(0xFFFFC277), Offset(368f + it * 21, 223f), Size(10f, 17f)) }
}
