package com.popcorn.live.ui.startup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.popcorn.live.R
import com.popcorn.live.catalog.CatalogPreparation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FRAME_PITCH = 1106f

@Composable
internal fun CatalogReel(
    scene: CatalogPreparation,
    complete: Boolean,
    seconds: FloatState,
    reduced: Boolean,
    transition: StartupTransition,
) {
    val frame = when (scene) {
        CatalogPreparation.Channels -> 0
        CatalogPreparation.Movies -> 1
        CatalogPreparation.Series -> 2
        else -> return
    }
    val coast = rememberBackdrop(R.drawable.startup_coast)
    val sunset = rememberBackdrop(R.drawable.startup_sunset)
    val forest = rememberBackdrop(R.drawable.startup_forest)
    val position = animateFloatAsState(frame.toFloat(), tween(620), label = "Avance de la pellicule")
    val lights = remember { ProjectionLights() }
    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = smoothStep((seconds.floatValue - 1.51f) / .62f) * (1f - smoothStep(transition.elapsed / 240f))
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val t = if (reduced) 0f else seconds.floatValue
            val cursor = if (reduced) frame.toFloat() else position.value
            val middle = cursor.roundToInt()
            withTransform({
                translate(size.width / 2f, size.height * (473f / 1080f))
                scale(.91f * size.width / 1920f, .91f * size.height / 1080f, Offset.Zero)
            }) {
                drawRect(Color(0xFF0A080A), Offset(-1100f, -271f), Size(2200f, 542f))
                for (i in middle - 1..middle + 1) {
                    val index = (i + 3) % 3
                    val x = (i - cursor) * FRAME_PITCH
                    val light = smoothStep((1020f - abs(x)) / 927f)
                    val picture = when (index) {
                        0 -> coast.value
                        1 -> sunset.value
                        else -> forest.value
                    }
                    withTransform({ translate(x - 540f, -230f) }) {
                        if (picture != null) drawImage(
                            picture, dstSize = IntSize(1080, 460), alpha = .43f + .57f * light,
                        )
                        if (light > .05f) clipRect(0f, 0f, 1080f, 460f) {
                            when (index) {
                                0 -> {
                                    rotateRad(.15f + .19f * sin(t * 1.94f), Offset(764f, 160f)) {
                                        drawPath(lights.beam, lights.ray, alpha = light)
                                    }
                                    for (j in 0 until 16) {
                                        glow(lights.gold, 346f + 74f * sin(7f * j + 2.18f + t * .43f),
                                            310f + j * 4.8f, 25f + j * 1.8f, 1.8f, light * (.22f + .22f * sin(t * 3f + j)))
                                    }
                                }
                                1 -> {
                                    glow(lights.gold, 642f, 227f, 503f, 181f, light * (.055f + .026f * sin(t * 1.8f)))
                                    for (j in 0 until 37) {
                                        val shimmer = .5f + .5f * sin(j * 33.67f + t * 3.1f)
                                        glow(lights.white, 470f + sin(j * 94.27f + t * .42f) * 188f,
                                            350f + j * 19 % 89, 8f + 22f * (j % 5) / 5f, 1.35f, light * .49f * shimmer * shimmer)
                                    }
                                }
                                2 -> {
                                    for (j in 0 until 41) {
                                        val x0 = 160f + j * 137 % 749 + sin(j * 1.78f + t * .64f) * 21f
                                        val y = 380f + 54f * sin(j * 8.46f + t * .58f)
                                        val pulse = .5f + .5f * cos(3.21f * j + t * 1.87f)
                                        val energy = pulse * pulse * pulse * light
                                        val radius = 5f + 7f * energy
                                        glow(lights.gold, x0, y, radius, radius, energy * .48f)
                                        glow(lights.white, x0, y, 1.92f, 1.92f, energy * .9f)
                                    }
                                }
                            }
                        }
                    }
                    for (hole in -11..11) {
                        val px = x + hole * (FRAME_PITCH / 23f)
                        if (abs(px) > 1080f) continue
                        val shine = (1.11f - abs(px - 87f * sin(t * .81f)) / 970f).coerceIn(0f, 1f)
                        for (row in -1..1 step 2) {
                            drawRoundRect(Color(0xFFEDD3AD), Offset(px - 13f, row * 250f - 9f),
                                Size(26f, 18f), CornerRadius(3.8f), alpha = .24f + .74f * shine)
                        }
                    }
                }
                drawRect(lights.edges, Offset(-1100f, -271f), Size(2200f, 542f))
                glow(lights.gold, 239f, -272f, 532f, 20f, .17f)
                glow(lights.gold, -184f, 265f, 613f, 12f, .12f)
            }
        }
        Text(
            text = when {
                complete -> "Ton catalogue est prêt"
                frame == 0 -> "Chargement des chaînes…"
                frame == 1 -> "Chargement des films…"
                else -> "Chargement des séries…"
            },
            color = Color(0xFFFFF7E7),
            style = MaterialTheme.typography.headlineSmall,
            fontSize = 29.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.offset(y = maxHeight * (247f / 1080f)),
        )
    }
}

private class ProjectionLights {
    val gold = lightBrush(Color(0xFFFFBF60))
    val white = lightBrush(Color(0xFFFFF9D3))
    val beam = Path().apply {
        moveTo(764f, 155f)
        lineTo(-36f, 63f)
        lineTo(-36f, 253f)
        lineTo(764f, 166f)
        close()
    }
    val ray = Brush.horizontalGradient(
        0f to Color(0x00FFEEAA), .89f to Color(0x5AFFECB0), 1f to Color(0xCCFFF6BB), startX = -18f, endX = 764f,
    )
    val edges = Brush.horizontalGradient(
        0f to Color(0xFD050407), .11f to Color(0xBB060408), .26f to Color.Transparent,
        .74f to Color.Transparent, .89f to Color(0xBB060408), 1f to Color(0xFD050407),
        startX = -1090f, endX = 1090f,
    )
}
