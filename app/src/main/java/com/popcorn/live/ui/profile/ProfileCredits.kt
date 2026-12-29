package com.popcorn.live.ui.profile

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.core.content.res.ResourcesCompat
import com.popcorn.live.R
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.user.ViewerProfile
import kotlin.math.sin
import kotlin.random.Random

internal val ProfileTheme.glow: Color
    get() = when (this) {
        ProfileTheme.PREMIERE -> Color(0xFFFFAC43)
        ProfileTheme.NEON -> Color(0xFFED539D)
        ProfileTheme.ART_DECO -> Color(0xFFE2AD54)
        ProfileTheme.COSMOS -> Color(0xFF62B8FF)
        ProfileTheme.WESTERN -> Color(0xFFFF9C39)
        ProfileTheme.GIVRE -> Color(0xFFAD80FF)
    }

internal val ProfileTheme.light: Color
    get() = when (this) {
        ProfileTheme.PREMIERE -> Color(0xFFFFEBAD)
        ProfileTheme.NEON -> Color(0xFF9BEEFF)
        ProfileTheme.ART_DECO -> Color(0xFFFFE8A0)
        ProfileTheme.COSMOS -> Color(0xFFE3F6FF)
        ProfileTheme.WESTERN -> Color(0xFFFFE0A6)
        ProfileTheme.GIVRE -> Color(0xFFF2DBFF)
    }

@Composable
internal fun ProfileCredits(profile: ViewerProfile, onFinished: () -> Unit) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val time = remember(profile, reduced) { Animatable(if (reduced) 2_200f else 0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(time) {
        if (!reduced) time.animateTo(2_200f, tween(2_200, easing = LinearEasing))
        finish()
    }

    val context = LocalContext.current
    val nameFont = remember(context, profile.theme) {
        when (profile.theme) {
            ProfileTheme.ART_DECO, ProfileTheme.WESTERN -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            else -> ResourcesCompat.getFont(context, R.font.geist_bold)
        }
    }
    val titleFont = remember(context) { ResourcesCompat.getFont(context, R.font.geist_medium) }
    val glow = profile.theme.glow
    val light = profile.theme.light
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0xFF04040A))
            .clearAndSetSemantics { contentDescription = "À l’affiche, ${profile.name}" },
    ) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val w = size.width
            val h = size.height
            val aura = Brush.radialGradient(
                listOf(glow.copy(alpha = .4f), glow.copy(alpha = 0f)), Offset(w * .5f, h * .94f), w * .5f,
            )
            val beam = Brush.radialGradient(listOf(light.copy(alpha = .13f), light.copy(alpha = 0f)), radius = h)
            val random = Random(27)
            val dust = List(135) { Offset(random.nextFloat() * w, random.nextFloat() * h) }
            val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = titleFont
                color = light.toArgb()
                textSize = w * .0113f
                textAlign = Paint.Align.CENTER
                letterSpacing = .58f
            }
            val rules = Brush.horizontalGradient(
                0f to Color.Transparent, .2f to glow, .8f to glow, 1f to Color.Transparent,
                startX = w * .36f, endX = w * .64f,
            )
            val name = profile.name
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                typeface = nameFont
                textSize = 100f
            }
            // Measure the same individual letters that will be animated, including spaces.
            val advances = FloatArray(name.length) { i ->
                paint.measureText(name, i, i + 1) / 100f - .047f
            }
            val length = advances.sum() + .047f
            paint.textSize = minOf(w * .106f, w * .85f / length)
            paint.shader = LinearGradient(
                0f, -paint.textSize * .83f, paint.textSize * .15f, paint.textSize * .15f,
                intArrayOf(Color.White.toArgb(), light.toArgb(), glow.toArgb()),
                floatArrayOf(.15f, .68f, 1f), Shader.TileMode.CLAMP,
            )
            val stagger = minOf(65f, 620f / name.length)
            onDrawBehind {
                val ms = time.value
                drawRect(aura)
                repeat(3) { i ->
                    rotate(i * 28f - 35f + ms * .005f, Offset(w * .5f, -h * .22f)) {
                        scale(.31f, 1f, center) { drawCircle(beam, h) }
                    }
                }
                dust.forEachIndexed { i, point ->
                    val y = (point.y + h - ms * .000022f * h) % h
                    val alpha = (.35f + .25f * sin(i + ms * .0014f)) * sin(y / h * 3.14f)
                    drawCircle(light, w * (.0006f + i % 3 * .00045f), Offset(point.x, y), alpha = alpha)
                }
                val titleY = h * .47f
                drawLine(rules, Offset(w * .36f, titleY), Offset(w * .42f, titleY), w * .001f)
                drawLine(rules, Offset(w * .58f, titleY), Offset(w * .64f, titleY), w * .001f)
                drawContext.canvas.nativeCanvas.drawText("À L’AFFICHE", center.x, titleY + title.textSize * .35f, title)
                var x = (w - length * paint.textSize) / 2
                name.indices.forEach { i ->
                    val progress = PopcornMotion.Easing.transform(((ms - 520f - i * stagger) / 620f).coerceIn(0f, 1f))
                    val y = h * .6f + paint.textSize * .35f + w * .03f * (1f - progress)
                    translate(x, y) {
                        scale(1f, .28f + .72f * progress, Offset.Zero) {
                            paint.alpha = (255f * progress).toInt()
                            drawContext.canvas.nativeCanvas.drawText(name, i, i + 1, 0f, 0f, paint)
                        }
                    }
                    x += advances[i] * paint.textSize
                }
            }
        })
        PopcornBrand(Modifier.offset(maxWidth * .0565f, maxHeight * .044f).width(maxWidth * .1365f))
        ProfileInitial(
            profile.name.first(), profile.theme,
            Modifier.align(Alignment.TopCenter).offset(y = maxHeight * .24f).size(maxWidth * .103f)
                .graphicsLayer {
                    val progress = PopcornMotion.Easing.transform(((time.value - 300f) / 710f).coerceIn(0f, 1f))
                    alpha = progress
                    rotationZ = -16f * (1f - progress)
                    scaleX = .45f + .55f * progress
                    scaleY = scaleX
                    translationY = size.height * .29f * (1f - progress)
                }
                .border(maxWidth * .0018f, Color.White.copy(alpha = .6f), CircleShape),
        )
        Spacer(Modifier.matchParentSize().drawWithCache {
            val open = CubicBezierEasing(.65f, 0f, .16f, 1f)
            val wing = Size(size.width * .501f, size.height)
            val folds = Brush.horizontalGradient(
                0f to Color(0xFF1D030D), .2f to Color(0xFF52091A), .47f to Color(0xFF80132A),
                .8f to Color(0xFF340510), 1f to Color(0xFF13020A),
                endX = wing.width * .15f, tileMode = TileMode.Repeated,
            )
            val shade = Brush.verticalGradient(0f to Color(0x77000000), .6f to Color.Transparent, 1f to Color(0x88000000))
            val flash = Brush.radialGradient(listOf(Color(0xFFFFF7DD), Color.Transparent), radius = size.width * .45f)
            onDrawBehind {
                val ms = time.value
                if (ms in 270f..910f) drawRect(flash, alpha = .52f * sin((ms - 270f) / 640f * 3.14f))
                if (ms < 820f) {
                    val shift = wing.width * open.transform(ms / 820f)
                    repeat(2) { side ->
                        translate(if (side == 0) -shift else size.width - wing.width + shift) {
                            drawRect(folds, size = wing)
                            drawRect(shade, size = wing)
                        }
                    }
                }
            }
        })
    }
}
