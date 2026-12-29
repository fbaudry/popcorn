package com.popcorn.live.ui.startup

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.popcorn.live.R
import com.popcorn.live.catalog.CatalogPreparation
import kotlin.math.PI
import kotlin.math.sin

private const val EXIT_MILLIS = 450
private const val LOGO_RATIO = 720f / 224f

internal class StartupTransition {
    var elapsed by mutableFloatStateOf(0f)
    var preparingNavigation by mutableStateOf(false)
    var logoSlot by mutableStateOf<Rect?>(null)
        private set
    private var cardPlaced by mutableStateOf(false)
    val ready get() = cardPlaced && logoSlot != null

    // Keep the header's real layout and a single visible logo until the two coincide.
    val logoTarget = Modifier.onGloballyPositioned { logoSlot = it.boundsInRoot() }.drawWithContent { }
    val firstCard = Modifier.onGloballyPositioned { cardPlaced = true }

    val cards = Modifier.reveal(120f, 410f)
    val navigation = Modifier.reveal(165f, 425f)
    val information = Modifier.reveal(205f, EXIT_MILLIS.toFloat())

    private fun Modifier.reveal(start: Float, end: Float) = graphicsLayer {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        // Render once behind the opaque theater so texture uploads don't block the moving logo.
        alpha = if (elapsed == 0f) 1f else smoothStep((elapsed - start) / (end - start))
    }
}

@Composable
internal fun StartupSplash(transition: StartupTransition, phase: CatalogPreparation, onFinished: () -> Unit) {
    var scene by remember { mutableStateOf<CatalogPreparation?>(null) }
    LaunchedEffect(phase) {
        if (phase == CatalogPreparation.Channels || phase == CatalogPreparation.Movies ||
            phase == CatalogPreparation.Series
        ) scene = phase
    }
    val motion = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val reduced = motion?.scaleFactor == 0f
    val seconds = remember(reduced) { mutableFloatStateOf(if (reduced) 2.82f else 0f) }

    // A ready catalog can take over in the pause after any complete sweep.
    val betweenSweeps by remember(seconds) {
        derivedStateOf { reflectionProgress(seconds.floatValue) == 1f }
    }
    val readyToLeave = transition.ready && (reduced || betweenSweeps)
    LaunchedEffect(readyToLeave, reduced) {
        if (readyToLeave) {
            // Measure the first TV grid in the still frame before the logo starts moving.
            transition.preparingNavigation = true
            withFrameNanos { }
        }
        if (reduced) {
            if (readyToLeave) onFinished()
            return@LaunchedEffect
        }
        var previous = withFrameNanos { it }
        while (transition.elapsed < EXIT_MILLIS) {
            withFrameNanos { now ->
                val scale = motion?.scaleFactor ?: 1f
                val frameMillis = (now - previous) / 1_000_000f
                previous = now
                if (scale <= 0f) return@withFrameNanos
                if (readyToLeave) {
                    // A slow first GPU upload must not skip the logo's path on Fire TV.
                    transition.elapsed += frameMillis.coerceAtMost(50f) / scale
                } else {
                    seconds.floatValue += frameMillis / 1000f / scale
                }
            }
        }
        onFinished()
    }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize(),
    ) {
        val frameWidth = constraints.maxWidth.toFloat()
        val frameHeight = constraints.maxHeight.toFloat()
        StartupTheater(
            seconds,
            Modifier.matchParentSize().graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = 1f - smoothStep(transition.elapsed / 360f)
            },
        )
        val reel = scene
        if (reel != null) {
            CatalogReel(reel, phase == CatalogPreparation.Ready, seconds, reduced, transition)
        }
        StartupLogo(
            seconds = seconds,
            reduced = reduced,
            modifier = Modifier.offset(y = maxHeight * (-63f / 1080f))
                .fillMaxWidth(.375f).aspectRatio(LOGO_RATIO)
                .graphicsLayer {
                    val lift = if (reel == null) 0f else smoothStep((seconds.floatValue - 1.34f) / .56f)
                    val startScale = 1f - (1f - 336f / 720f) * lift
                    val rise = -frameHeight * (349f / 1080f) * lift
                    scaleX = startScale
                    scaleY = startScale
                    translationY = rise
                    val slot = transition.logoSlot ?: return@graphicsLayer
                    val targetWidth = minOf(slot.width, slot.height * LOGO_RATIO)
                    val progress = smoothStep(transition.elapsed / EXIT_MILLIS)
                    scaleX = startScale + (targetWidth / size.width - startScale) * progress
                    scaleY = scaleX
                    translationX = (slot.left + targetWidth / 2f - frameWidth / 2f) * progress
                    translationY = rise + (slot.center.y - frameHeight * (477f / 1080f) - rise) * progress -
                        frameHeight * (45f / 1080f) * sin(PI.toFloat() * progress)
                },
        )
        if (reel == null) Text(
            text = stringResource(R.string.startup_preparing_catalog),
            color = Color(0xFFEFEAE4),
            style = MaterialTheme.typography.headlineSmall,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.offset(y = maxHeight * (147f / 1080f))
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = smoothStep((seconds.floatValue - 1.17f) / .4f) * (1f - smoothStep(transition.elapsed / 140f))
                },
        )
    }
}
