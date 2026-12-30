package com.popcorn.live.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val entrance = CubicBezierEasing(.17f, .8f, .25f, 1f)
private val exit = CubicBezierEasing(.2f, .72f, .24f, 1f)
private val breathe = CubicBezierEasing(.42f, 0f, .58f, 1f)

private class Scene(var page: PremierePage, previousStep: String?, reduced: Boolean) {
    val clock = Animatable(if (reduced) 1400f else 0f)
    val backwards = previousStep != null && page.route.indexOf(previousStep) > page.route.indexOf(page.step)
    val intro = page.step == "intro"
    val stagger = minOf(43f, 305f / when (page.step) {
        "profile" -> 10
        "prefs", "sports" -> 9
        "interests" -> 12
        "genres" -> 15
        "channels" -> 3 + page.channels.size
        "casting" -> 3 + page.titles.size
        else -> 7
    })
}

private class LastScene(var current: Scene? = null)
private val LocalScene = staticCompositionLocalOf<Scene?> { null }

@Composable
internal fun PremiereTransition(page: PremierePage, content: @Composable (PremierePage) -> Unit) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    // Keep at most one exiting composition. Capture the latest choices only after a successful frame.
    val last = remember { LastScene() }
    val current = remember(page.step, reduced) { Scene(page, last.current?.page?.step, reduced) }
    var old by remember(current) { mutableStateOf(last.current?.takeIf { !reduced && it.page.step != page.step }) }
    SideEffect {
        current.page = page
        last.current = current
    }
    LaunchedEffect(current) {
        if (!reduced) {
            val end = if (current.intro) 1400 else if (current.page.step == "reveal") 270 else 930
            current.clock.animateTo(end.toFloat(), tween(end, easing = LinearEasing)) {
                if (value >= 270f) old = null
            }
        }
    }

    val illustrations = remember { PremiereIllustrations() }
    if (page.step != "intro") LaunchedEffect(illustrations) {
        withContext(Dispatchers.Default) {
            for (image in illustrations.sports) {
                ensureActive()
                image.value
            }
        }
    }
    CompositionLocalProvider(LocalIllustrations provides illustrations) {
        Box(Modifier.fillMaxSize()) {
            PremiereBackdrop(page)
            for (scene in listOfNotNull(old, current)) key(scene.page.step) {
                val leaving = scene !== current
                val modifier = if (!leaving) Modifier else Modifier.clearAndSetSemantics { }.graphicsLayer {
                    val t = exit.transform((current.clock.value / 270f).coerceIn(0f, 1f))
                    alpha = 1f - t
                    translationY = size.height * t * if (current.backwards) .022f else -.022f
                    scaleX = 1f - .011f * t
                    scaleY = scaleX
                }
                Box(modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalScene provides scene) {
                        content(if (leaving) scene.page else page)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.premiereEnter(index: Int): Modifier {
    val scene = LocalScene.current ?: return this
    val delay = if (scene.intro) 78f + 98f * index else 95f + minOf(305f, scene.stagger * index)
    val duration = if (scene.intro) 820f else 520f
    val distance = when {
        scene.backwards -> (-12.16).dp
        scene.intro -> 22.4.dp
        else -> 17.92.dp
    }
    val ticket = scene.page.step == "ticket" && index == 2
    return graphicsLayer {
        val ms = scene.clock.value
        val t = entrance.transform(((ms - delay) / duration).coerceIn(0f, 1f))
        alpha = t
        translationY = distance.toPx() * (1f - t)
        if (ticket) {
            val turn = exit.transform(((ms - 45f) / 850f).coerceIn(0f, 1f))
            cameraDistance = 1267.2.dp.toPx()
            rotationX = -15f * (1f - turn)
            scaleX = .93f + .07f * turn
            scaleY = scaleX
        }
    }
}

private val tints = listOf(
    0xFFD68539, 0xFFE64587, 0xFFDA9952, 0xFF6A67EC, 0xFFE67034, 0xFF499ACC,
)

private fun alternate(seconds: Float, period: Float): Float =
    breathe.transform(1f - abs(seconds / period % 2f - 1f))

@Composable
internal fun PremiereBackdrop(page: PremierePage) {
    val intro = page.step == "intro"
    val reel = page.step == "reveal"
    val theme = if (intro) 0 else page.draft.theme
    val speed = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val seconds = remember { mutableFloatStateOf(0f) }
    val compact = android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q
    val settle = compact && !intro && page.step != "ticket"
    LaunchedEffect(speed, page.step) {
        if (speed <= 0f || reel) return@LaunchedEffect
        val start = withFrameNanos { it }
        val origin = seconds.floatValue
        var previous = start
        // On older sticks let the faint dust settle after the entrance of a grid.
        while (!settle || previous - start < 1_600_000_000L) withFrameNanos { now ->
            // Dust moves less than two reference pixels per update at 30 Hz.
            if (now - previous >= 32_000_000L) {
                seconds.floatValue = origin + (now - start) / 1e9f / speed
                previous = now
            }
        }
    }
    val base = when {
        intro -> Color(0xFF090607)
        reel -> Color(0xFF060813)
        else -> Color(0xFF0C0E18)
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        // Cache the static gradients together, separate from the moving specks.
        if (!intro) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
    }.background(base)) {
        if (!intro && !reel) {
            Spacer(Modifier.matchParentSize().drawWithCache {
                val tint = Color(tints.getOrElse(theme) { tints.first() }).copy(alpha = .32f)
                val center = Offset(size.width * .82f, -size.height * .15f)
                val glow = Brush.radialGradient(listOf(tint, Color.Transparent), center, size.width * .67f)
                val night = Brush.linearGradient(listOf(Color(0xFF101220), Color(0xFF0C0E18)))
                onDrawBehind {
                    drawRect(night)
                    scale(1f, 1.4f, center) {
                        drawRect(glow, Offset(0f, center.y), Size(size.width, size.height - center.y))
                    }
                }
            })
        }
        Box(Modifier.matchParentSize().graphicsLayer {
            alpha = if (intro) 1f else if (reel) .55f else .38f
            if (intro && speed > 0f) {
                scaleX = 1f + .043f * alternate(seconds.floatValue, 22f)
                scaleY = scaleX
            }
        }) {
            PremiereDecor(theme, Modifier.matchParentSize())
            val shade = remember(intro, reel) {
                when {
                    intro -> Brush.verticalGradient(.75f to Color.Transparent, 1f to Color(0x9E080611))
                    reel -> Brush.verticalGradient(listOf(Color(0xC702050A), Color(0x910B0A14), Color(0xC7050612)))
                    else -> Brush.verticalGradient(
                        .15f to Color(0xA80A0C19), .64f to Color(0xDF080A14), 1f to Color(0xFA080915),
                    )
                }
            }
            Spacer(Modifier.matchParentSize().background(shade))
            if (intro) Spacer(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to Color(0xBA08060C), .57f to Color(0x1C070612), .84f to Color.Transparent,
            )))
        }
    }
    if (!reel && speed > 0f) Dust(intro, intro || page.step == "ticket") { seconds.floatValue }
}

@Composable
private fun Dust(intro: Boolean, bright: Boolean, seconds: () -> Float) {
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val w = size.width
        val h = size.height
        val radius = w * .008f
        val halo = Brush.radialGradient(listOf(Color(0x77FFBB62), Color.Transparent), Offset.Zero, radius)
        val beam = Brush.linearGradient(
            .44f to Color.Transparent, .5f to Color(0x13FFEDB7), .53f to Color.Transparent,
            start = Offset(w * .264f, -h * .257f), end = Offset(w * .736f, h * 1.257f),
        )
        onDrawBehind {
            val time = seconds()
            repeat(56) { i ->
                val t = (time + i * 3.579f % 14f) / (6 + i % 11) % 1f
                val x = (.26f + (i * 137 % 74) * .01f + .04f * t) * w
                val y = (.04f + (i * 47 % 109) * .01f) * h - w * .19f * t
                val r = w * if (i % 9 == 0) .0017f else .000525f + (i % 4) * .00017f
                val opacity = when {
                    t < .3f -> 2.5f * t
                    t < .7f -> .75f - (t - .3f) * .75f
                    else -> (1f - t) * 1.5f
                } * if (bright) 1f else .22f
                translate(x + r, y + r) {
                    if (bright) drawCircle(halo, radius, Offset.Zero, opacity)
                    drawCircle(Color(0xFFFFE5A7), r, Offset.Zero, opacity)
                }
            }
            if (intro) {
                val t = alternate(time, 8f)
                rotate(-5f + 11f * t, Offset(w, 0f)) { drawRect(beam, alpha = .28f + .62f * t) }
            }
        }
    })
}
