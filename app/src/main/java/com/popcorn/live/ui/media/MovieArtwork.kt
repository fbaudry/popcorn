package com.popcorn.live.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.BitmapImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Scale
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.PopcornMotion

@Composable
internal fun rememberMoviePreview(
    movie: MediaItem,
    next: MediaItem?,
    previous: MediaItem?,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
): MoviePreview? {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    if (!lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return null
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val load by rememberUpdatedState(loadFocusDetails)
    val window = remember(scope, context) {
        MoviePanoramaWindow(scope, { load(it) }) { url ->
            val request = ImageRequest.Builder(context).data(url).size(1280, 720).scale(Scale.FIT).build()
            val result = context.imageLoader.execute(request) as? SuccessResult
            val bitmap = (result?.image as? BitmapImage)?.bitmap
            bitmap?.takeIf { it.width > it.height }?.asImageBitmap()
        }
    }
    var preview by remember(movie.id) { mutableStateOf<MoviePreview?>(null) }
    LaunchedEffect(window, movie.id, next?.id, previous?.id) {
        window.focus(movie, next, previous) { preview = it }
    }
    return preview
}

@Composable
internal fun reducedCinemaMotion(): Boolean =
    rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f

@Composable
internal fun cinemaArtworkOpacity(animate: Boolean, identity: Any? = null): State<Float> {
    val fade = animate && !reducedCinemaMotion()
    val opacity = remember(identity, fade) { Animatable(if (fade) 0f else 1f) }
    if (fade) LaunchedEffect(opacity) {
        opacity.animateTo(1f, tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing))
    }
    return opacity.asState()
}

@Composable
internal fun MovieCatalogPanorama(panorama: ImageBitmap?) {
    Box(Modifier.fillMaxSize().background(Obsidian))
    if (panorama == null) return
    val opacity = cinemaArtworkOpacity(true, panorama)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }) {
        Image(
            panorama, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
        )
        Box(
            Modifier.matchParentSize().background(MovieTitleShade).background(
                Brush.verticalGradient(0f to Obsidian.copy(alpha = .78f), .22f to Color.Transparent),
            ),
        )
    }
}

private val MovieTitleShade = Brush.horizontalGradient(
    0f to Obsidian.copy(.94f), .36f to Obsidian.copy(.82f), .54f to Obsidian.copy(.6f), .76f to Color.Transparent,
)
