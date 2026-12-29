package com.popcorn.live.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.popcorn.live.ui.theme.Obsidian

@Composable
internal fun ArtworkBackdrop(
    imageUrl: String?,
    modifier: Modifier = Modifier,
    baseColor: Color = Obsidian,
) {
    Box(modifier.background(baseColor)) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxWidth(0.72f).fillMaxHeight().align(Alignment.CenterEnd),
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0f to baseColor,
                    0.32f to baseColor,
                    0.60f to baseColor.copy(alpha = 0.82f),
                    1f to baseColor.copy(alpha = 0.20f),
                ),
            ),
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to baseColor.copy(alpha = 0.08f),
                    0.55f to Color.Transparent,
                    1f to baseColor.copy(alpha = 0.92f),
                ),
            ),
        )
    }
}
