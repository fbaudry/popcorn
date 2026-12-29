package com.popcorn.live.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.R
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.user.ProfileTheme
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun ProfileCinema(
    letter: Char,
    theme: ProfileTheme,
    name: String,
    canGoBack: Boolean,
    typing: Boolean,
    content: @Composable () -> Unit,
) {
    // Keep the projected letter anchored to the popcorn bucket in the 16:9 artwork.
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val density = minOf(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
        CompositionLocalProvider(LocalDensity provides Density(density, LocalDensity.current.fontScale)) {
            Box(Modifier.size(1280.dp, 720.dp)) {
                AsyncImage(
                    model = R.drawable.connection_cinema,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                PopcornBrand(Modifier.offset(72.dp, 39.dp).width(175.dp))
                ProjectorLight(theme, letter, name, typing)
                ProfileInitial(letter, theme, Modifier.offset(822.dp, 13.dp).size(352.dp), badge = false)
                content()
                Text(
                    text = (if (canGoBack) "←  Retour      " else "") + "↔  Déplacer      OK  Valider" +
                        if (typing) "      ↵  Continuer après saisie directe" else "",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFFD1CACC),
                    modifier = Modifier.offset(76.dp, 668.dp).clearAndSetSemantics { },
                )
            }
        }
    }
}

@Composable
private fun ProjectorLight(theme: ProfileTheme, letter: Char, name: String, typing: Boolean) {
    val dust = remember { Animatable(0f) }
    LaunchedEffect(theme, letter) {
        dust.snapTo(0f)
        dust.animateTo(1f, tween(3_500, easing = LinearEasing))
    }
    val grain = ImageBitmap.imageResource(R.drawable.popcorn_startup_grain)
    val jump = remember { Animatable(1f) }
    var previousLength by remember { mutableIntStateOf(name.length) }
    LaunchedEffect(name) {
        val added = typing && name.length > previousLength
        previousLength = name.length
        if (added) {
            jump.snapTo(0f)
            jump.animateTo(1f, tween(730, easing = LinearEasing))
        } else {
            jump.snapTo(1f)
        }
    }
    Spacer(Modifier.offset(x = 690.dp).size(590.dp, 505.dp).drawWithCache {
        val glow = Brush.radialGradient(
            listOf(theme.glow.copy(alpha = .15f), Color.Transparent),
            center = Offset(308.dp.toPx(), 195.dp.toPx()),
            radius = 306.dp.toPx(),
        )
        val random = Random(41)
        val sparks = List(98) { Offset(random.nextFloat(), random.nextFloat() - .5f) }
        onDrawBehind {
            drawRect(glow)
            val t = dust.value
            sparks.forEachIndexed { i, point ->
                val u = (point.x + t * .07f) % 1f
                val x = size.width * (1f - u * (.55f + .59f * point.y))
                val y = 380.dp.toPx() * u * (.87f + .23f * point.y)
                drawCircle(
                    theme.light, (.65f + i % 3 * .55f).dp.toPx(), Offset(x, y),
                    alpha = sin(u * 3.14f) * (.4f + .25f * sin(i + t * 4f)),
                )
            }
            val f = jump.value
            if (f < 1f) {
                for (side in -1..1 step 2) {
                    val x = (308f + side * (75f + 98f * f)).dp.toPx()
                    val y = (252f - (261f + side * 40f) * f + 320f * f * f).dp.toPx()
                    rotate(side * 310f * f, Offset(x, y)) {
                        drawImage(
                            grain,
                            dstOffset = IntOffset((x - 13.dp.toPx()).toInt(), (y - 11.dp.toPx()).toInt()),
                            dstSize = IntSize(26.dp.roundToPx(), 22.dp.roundToPx()),
                            alpha = minOf(1f, (1f - f) * 3f),
                        )
                    }
                }
            }
        }
    })
}
