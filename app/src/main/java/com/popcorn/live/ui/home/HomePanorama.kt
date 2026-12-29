package com.popcorn.live.ui.home

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Scale
import com.popcorn.live.R
import com.popcorn.live.ui.theme.PopcornMotion
import kotlinx.coroutines.delay

private val TitleShade = Brush.horizontalGradient(
    0f to Color(0xF5000000),
    .32f to Color(0xE0000000),
    .52f to Color(0x99000000),
    .72f to Color.Transparent,
)
private val EdgeShade = Brush.verticalGradient(
    0f to Color(0xB8000000),
    .12f to Color(0x88000000),
    .26f to Color.Transparent,
    .57f to Color.Transparent,
    .82f to Color(0xCC000000),
    1f to Color(0xF5000000),
)

@Composable
internal fun HomePanorama(card: HomeCard, programmeImage: String?, reducedMotion: Boolean) {
    val artwork = when (card) {
        is HomeCard.Channel -> programmeImage ?: card.sport?.event?.imageUrl
        is HomeCard.Resume -> card.image
        HomeCard.Browse -> null
    }
    CinemaPanorama(
        artwork, reducedMotion, artworkWidth = if (card is HomeCard.Resume) .72f else 1f,
        selection = card.key, zapping = card is HomeCard.Channel,
    )
}

@Composable
internal fun CinemaPanorama(
    artwork: String?,
    reducedMotion: Boolean,
    artworkWidth: Float = 1f,
    selection: String? = null,
    zapping: Boolean = false,
) {
    // Only defer image requests during a burst. Focus, title and OK follow every key.
    var previousChange by remember { mutableLongStateOf(0L) }
    val ready = if (artwork.isNullOrBlank() || reducedMotion || selection == null) true else {
        var settled by remember(selection) { mutableStateOf(false) }
        LaunchedEffect(selection) {
            val now = SystemClock.uptimeMillis()
            val rapid = now - previousChange < 132L
            previousChange = now
            if (rapid) delay(105)
            settled = true
        }
        settled
    }
    val fadeMillis = when {
        reducedMotion -> 0
        zapping -> PopcornMotion.CONTEXT_MILLIS
        else -> PopcornMotion.PANORAMA_MILLIS
    }
    val context = LocalContext.current
    val cinema = remember(context) {
        ImageRequest.Builder(context)
            .data(R.drawable.connection_cinema)
            .size(1280, 720)
            .build()
    }
    Box(Modifier.fillMaxSize()) {
        // One stable background for channels without artwork and while the next image loads.
        AsyncImage(
            model = cinema,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        if (ready && !artwork.isNullOrBlank()) key(artwork) {
            val image = remember(context, artwork, fadeMillis) {
                ImageRequest.Builder(context)
                    .data(artwork)
                    .size(1280, 720)
                    .scale(Scale.FIT)
                    .crossfade(fadeMillis)
                    .build()
            }
            AsyncImage(
                model = image,
                contentDescription = null,
                modifier = Modifier.fillMaxHeight().fillMaxWidth(artworkWidth)
                    .align(Alignment.CenterEnd),
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -.58f),
            )
        }
        Box(Modifier.matchParentSize().background(TitleShade).background(EdgeShade))
    }
}
