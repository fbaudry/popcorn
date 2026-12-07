package com.popcorn.live.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.ui.components.MediaMetadataLine
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.delay

internal data class MediaFocusDetails(val synopsis: String?, val releaseDate: String?)

@Composable
internal fun MediaFocusPanel(
    item: MediaItem?,
    catalogRevision: Long?,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(SurfaceLow),
    ) {
        val seed = item ?: return@Box
        key(seed.kind, seed.id) {
            val card = rememberLoadedMediaCard(seed.kind, seed.id, catalogRevision)
            val selected = card.item ?: seed
            val fade = remember { Animatable(.75f) }
            LaunchedEffect(fade) {
                fade.animateTo(1f, tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing))
            }
            val catalogSynopsis = selected.plot?.takeIf(String::isNotBlank)
            val catalogReleaseDate = selected.releaseDate?.takeIf(String::isNotBlank)
            val details by produceState<MediaFocusDetails?>(null, selected, card.isLoading) {
                value = null
                if (!card.isLoading && (catalogSynopsis == null || catalogReleaseDate == null)) {
                    delay(280)
                    value = loadFocusDetails(selected)
                }
            }
            val synopsis = catalogSynopsis ?: details?.synopsis?.takeIf(String::isNotBlank)
            val releaseDate = catalogReleaseDate ?: details?.releaseDate?.takeIf(String::isNotBlank)
            val presentation = mediaTitlePresentation(selected.name, releaseDate)
            val metadata = catalogMetadataLabel(releaseDate, selected.rating)
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(0.65f)) {
                    AsyncImage(
                        model = selected.posterUrl ?: seed.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        Modifier.matchParentSize().background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.38f to Color.Transparent,
                                0.78f to SurfaceLow.copy(alpha = 0.86f),
                                1f to SurfaceLow,
                            ),
                        ),
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().graphicsLayer { alpha = fade.value }
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Text(
                        presentation.title,
                        color = TextPrimary,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (metadata.isNotBlank() || presentation.versionLabels.isNotEmpty()) {
                        MediaMetadataLine(metadata, presentation.versionLabels)
                    }
                    val description = synopsis ?: selected.genre?.takeIf(String::isNotBlank)
                    if (description != null) {
                        Text(
                            description,
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
