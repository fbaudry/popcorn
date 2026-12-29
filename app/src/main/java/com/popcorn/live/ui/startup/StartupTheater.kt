package com.popcorn.live.ui.startup

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.popcorn.live.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun StartupTheater(seconds: FloatState, modifier: Modifier) {
    val theater = rememberBackdrop(R.drawable.popcorn_startup_theater)
    val beam = rememberBackdrop(R.drawable.popcorn_startup_beam)
    val dust = remember {
        val random = Random(281)
        Array(306) { Mote(random, large = it % 18 == 0) }
    }
    val blue = remember { lightBrush(Color(0xFFC9E5FF)) }

    Canvas(modifier) {
        val time = seconds.floatValue
        val opacity = .72f + .28f * smoothStep((time - .025f) / .635f)
        if (theater.value == null || opacity < 1f) drawRect(Color(0xFF040508))
        scale(size.width / 1920f, size.height / 1080f, pivot = Offset.Zero) {
            theater.value?.let {
                drawImage(it, alpha = opacity)
            }

            // The grain reaches the bucket at frame 63 of the 60 fps ricochet.
            val power = smoothStep((time - 1.025f) / .56f)
            if (power == 0f) return@scale
            val light = beam.value ?: return@scale
            val angle = .014f * sin(time * 1.06f - 3f) + .005f * sin(time * 2.87f)
            rotateRad(angle, pivot = Offset(1800f, -76f)) {
                drawImage(
                    light,
                    dstOffset = IntOffset(-27, -22),
                    dstSize = IntSize(1974, 1124),
                    alpha = power * (.91f + .08f * sin(time * 1.84f - 1.73f)),
                    blendMode = BlendMode.Plus,
                )
            }
            glow(blue, 1450f, 133f, 565f, 370f, power * (.06f + .032f * cos(time * 1.84f)))
            for (mote in dust) {
                val phase = time * mote.speed + mote.phase
                val x = mote.x + cos(phase) * mote.dx
                val y = mote.y + sin(phase * .83f) * mote.dy
                if (y < 1f || y > 781f) continue
                val distance = ((1800f - x) * .602f - y - 76f) / (72f + .12f * (1800f - x))
                val flicker = .5f + .5f * sin(phase * 2.3f)
                val alpha = mote.opacity * (.16f + .64f * flicker * flicker) * exp(-distance * distance)
                if (alpha >= .025f) glow(blue, x, y, mote.radius, mote.radius, alpha * power)
            }
        }
    }
}

// Don't block the first frame or the catalog on decoding the two full-screen images.
@Composable
internal fun rememberBackdrop(@DrawableRes id: Int): State<ImageBitmap?> {
    val resources = LocalResources.current
    return produceState<ImageBitmap?>(null, resources, id) {
        value = withContext(Dispatchers.IO) {
            ImageBitmap.imageResource(resources, id).also { it.prepareToDraw() }
        }
    }
}

private class Mote(random: Random, large: Boolean) {
    val x: Float
    val y: Float

    init {
        val distance = 134f + random.nextFloat() * 1220f
        val angle = .56f + (random.nextFloat() + random.nextFloat() - 1f) * .42f
        x = 1800f - cos(angle) * distance
        y = -76f + sin(angle) * distance
    }

    val phase = random.nextFloat() * 2f * PI.toFloat()
    val dx = 7f + random.nextFloat() * 19f
    val dy = 8f + random.nextFloat() * 61f
    val radius = if (large) 4f + random.nextFloat() * 6f else 1.1f + random.nextFloat() * 2.3f
    val opacity = .12f + random.nextFloat() * .7f
    val speed = .27f + random.nextFloat() * .56f
}

internal fun lightBrush(color: Color) = Brush.radialGradient(
    0f to color,
    .25f to color.copy(alpha = .8f),
    .5f to color.copy(alpha = .4f),
    .75f to color.copy(alpha = .1f),
    1f to color.copy(alpha = 0f),
    center = Offset.Zero,
    radius = 1f,
)

internal fun DrawScope.glow(brush: Brush, x: Float, y: Float, rx: Float, ry: Float, alpha: Float) {
    if (alpha < .004f) return
    withTransform({
        translate(x, y)
        scale(rx, ry, pivot = Offset.Zero)
    }) {
        drawCircle(brush, 1f, Offset.Zero, alpha = alpha, blendMode = BlendMode.Plus)
    }
}
