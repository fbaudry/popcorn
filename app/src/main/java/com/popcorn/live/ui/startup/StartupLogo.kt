package com.popcorn.live.ui.startup

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import com.popcorn.live.R
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private const val LAST_FRAME = 79f
private const val REFLECTION_PERIOD = 3.42f

@Composable
internal fun StartupLogo(
    seconds: FloatState,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val logo = ImageBitmap.imageResource(R.drawable.popcorn_brand)
    val grain = ImageBitmap.imageResource(R.drawable.popcorn_startup_grain)
    val lights = remember { LogoLights() }

    // These circles run through the transparent gap around each o in the 720 × 224 logo.
    val firstO = remember {
        Path().apply { addOval(Rect(Offset(318f, 120f), 41f)) }
    }
    val secondO = remember {
        Path().apply { addOval(Rect(Offset(544f, 120f), 41f)) }
    }

    Canvas(modifier, contentDescription = stringResource(R.string.app_name)) {
        val logoScale = minOf(size.width / logo.width, size.height / logo.height)
        withTransform({
            translate((size.width - logo.width * logoScale) / 2f, (size.height - logo.height * logoScale) / 2f)
            scale(logoScale, logoScale, pivot = Offset.Zero)
        }) {
            if (reduced) {
                drawImage(logo)
                return@withTransform
            }
            val time = seconds.floatValue
            val progress = time * 60f
            if (time in 0.7f..1.6f) drawBucketLight(time, lights.amber)
            if (progress >= LAST_FRAME) {
                drawProjectedLogo(logo, time, lights)
                return@withTransform
            }
            val pose = RicochetFrame(progress)
            // Impacts do not overlap. Only split the word while one letter is moving.
            clipRect(190f, 0f, 720f, 224f) {
                if (pose.firstOOffset == 0f && pose.secondOOffset == 0f) {
                    drawImage(logo)
                } else {
                    val letter = if (pose.firstOOffset != 0f) firstO else secondO
                    clipPath(letter, ClipOp.Difference) { drawImage(logo) }
                    translate(top = pose.firstOOffset + pose.secondOOffset) {
                        clipPath(letter) { drawImage(logo) }
                    }
                }
            }
            // Draw the bucket last so the moving grain disappears behind the popcorn.
            if (progress < 69f) {
                translate(pose.grainX, pose.grainY) {
                    glow(lights.amber, 0f, 0f, 52f, 52f, .11f)
                    rotate(pose.grainDegrees, pivot = Offset.Zero) {
                        drawImage(
                            grain,
                            topLeft = Offset(-grain.width / 2f, -grain.height / 2f),
                            alpha = smoothStep(time / .065f),
                        )
                    }
                }
            }
            translate(top = 3.5f * pose.bucketImpulse) {
                rotateRad(-.023f * pose.bucketImpulse, pivot = Offset(92f, 215f)) {
                    clipRect(0f, 0f, 190f, 224f) { drawImage(logo) }
                }
            }
            glow(lights.amber, 544f, 85f, 65f, 43f, .53f * pulse((progress - 18f) / 3.5f))
            glow(lights.amber, 318f, 85f, 65f, 43f, .53f * pulse((progress - 42f) / 3.5f))
        }
    }
}

private fun pulse(distance: Float) = exp(-distance * distance)

private fun DrawScope.drawBucketLight(time: Float, amber: Brush) {
    glow(amber, 100f, 33f, 260f, 245f, .29f * pulse((time - 1.13f) / .2f))
    val p = (time - 1.045f) / .54f
    if (p !in 0f..1f) return
    repeat(7) { i ->
        val angle = i * 7.35f + .95f
        val x = 99f + (i - 3) * 25f * p
        val y = 17f - p * (132f + 59f * sin(angle)) + 138f * p * p
        val radius = 1.4f + 2.5f * (.5f + .5f * cos(angle))
        glow(amber, x, y, radius, radius, .95f * smoothStep((1f - p) / .86f))
    }
}

private class LogoLights {
    val amber = lightBrush(Color(0xFFFFBF60))
    val white = lightBrush(Color(0xFFFFF9D3))
    val layer = Paint()
    val lettering = Rect(190f, 0f, 720f, 224f)
    val stripe = Brush.linearGradient(
        0f to Color(0x00FFFFFC),
        .25f to Color(0x0FFFFFFC),
        .43f to Color(0x8AFFFFFC),
        .52f to Color(0xF2FFFFFC),
        .58f to Color(0xD6FFFFFC),
        .76f to Color(0x1FFFFFFC),
        1f to Color(0x00FFFFFC),
        start = Offset(-132f, 70f),
        end = Offset(94f, 135f),
    )
}

// The reflection travels for 78% of each period, then rests beyond the last letter.
internal fun reflectionProgress(seconds: Float): Float {
    val elapsed = (seconds - 1.12f).coerceAtLeast(0f)
    return ((elapsed % REFLECTION_PERIOD) / (REFLECTION_PERIOD * .78f)).coerceAtMost(1f)
}

private fun DrawScope.drawProjectedLogo(logo: ImageBitmap, time: Float, lights: LogoLights) {
    val p = reflectionProgress(time)
    val x = 30f + 948f * (.73f * p + .27f * smoothStep(p))
    if (x < 40f || x > 890f) {
        drawImage(logo)
        return
    }

    val intensity = smoothStep((x - 115f) / 103f) * (1f - smoothStep((x - 733f) / 123f))
    glow(lights.amber, x, 115f, 227f, 158f, .19f * intensity)
    glow(lights.white, x, 111f, 85f, 104f, .18f * intensity)
    clipRect(0f, 0f, 190f, 224f) { drawImage(logo) }
    // Limit the source-atop blend to the letters, leaving the bucket and theater untouched.
    clipRect(190f, 0f, 720f, 224f) {
        drawContext.canvas.withSaveLayer(lights.lettering, lights.layer) {
            drawImage(logo)
            translate(left = x) {
                drawRect(lights.stripe, Offset(-190f, 0f), Size(380f, 224f), blendMode = BlendMode.SrcAtop)
            }
        }
    }

    fun glint(cx: Float, cy: Float, strength: Float) {
        val brightness = pulse((cx - x) / 50f) * strength
        glow(lights.white, cx, cy, 46f, 46f, .74f * brightness)
        glow(lights.white, cx, cy, 138f, 3f, .67f * brightness)
        glow(lights.amber, cx, cy, 6f, 21f, .55f * brightness)
    }
    glint(211f, 59f, .85f)
    glint(320f, 86f, 1f)
    glint(449f, 95f, .54f)
    glint(551f, 87f, 1f)
    glint(679f, 87f, .74f)
}
