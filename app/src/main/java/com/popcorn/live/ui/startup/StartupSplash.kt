package com.popcorn.live.ui.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.popcorn.live.R
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextSecondary

@Composable
internal fun StartupSplash(
    catalogReady: Boolean,
    onFinished: () -> Unit,
) {
    val reveal = remember { Animatable(1f) }

    LaunchedEffect(catalogReady) {
        if (catalogReady) {
            reveal.animateTo(0f, tween(PopcornMotion.CONTROLS_MILLIS, easing = PopcornMotion.Easing))
            onFinished()
        } else {
            reveal.snapTo(1f)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { alpha = reveal.value }
            .background(Brush.radialGradient(0f to SurfaceHighest, .55f to SurfaceLow, 1f to Obsidian)),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PopcornBrand(Modifier.width(268.dp).height(112.dp))
            if (!catalogReady) {
                LinearProgressIndicator(
                    modifier = Modifier.width(164.dp).height(4.dp),
                    color = Accent,
                    trackColor = OutlineGhost,
                )
            } else {
                LinearProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.width(164.dp).height(4.dp),
                    color = Accent,
                    trackColor = OutlineGhost,
                )
            }
            Text(
                text = stringResource(R.string.startup_preparing_catalog),
                color = TextSecondary,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
