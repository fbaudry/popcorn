package com.popcorn.live.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Scale
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.ui.home.CinemaPanorama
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
internal fun MovieCatalogPanorama(panorama: ImageBitmap?) {
    CinemaPanorama(null, reducedMotion = true)
    if (panorama == null) return
    val opacity = remember(panorama) { Animatable(0f) }
    LaunchedEffect(opacity) {
        opacity.animateTo(1f, tween(220, easing = PopcornMotion.Easing))
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }) {
        Image(
            panorama, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
        )
        Box(
            Modifier.matchParentSize().background(MovieTitleShade).background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = .78f), .22f to Color.Transparent),
            ),
        )
    }
}

private val MovieTitleShade = Brush.horizontalGradient(
    0f to Color(0xF0060709), .36f to Color(0xCA060709), .54f to Color(0x88060709), .76f to Color.Transparent,
)

@Composable
internal fun MovieArtwork(backdropUrl: String?, posterUrl: String?) {
    var failedBackdrop by remember(backdropUrl) { mutableStateOf(false) }
    var portrait by remember(backdropUrl) { mutableStateOf(false) }
    var failedPoster by remember(posterUrl) { mutableStateOf(false) }
    val useBackdrop = !failedBackdrop && !backdropUrl.isNullOrBlank()
    val url = if (useBackdrop) backdropUrl else posterUrl?.takeUnless { failedPoster || it == backdropUrl }
    val wide = useBackdrop && !portrait
    if (url.isNullOrBlank()) {
        CinemaPanorama(null, reducedMotion = true)
        return
    }
    val context = LocalContext.current
    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(0f to Obsidian, .45f to Obsidian, 1f to Color(0xFF30121C)),
        ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        key(url) {
            val image = remember(context) {
                ImageRequest.Builder(context).data(url).size(if (useBackdrop) 1280 else 480, 720).scale(Scale.FIT).build()
            }
            AsyncImage(
                model = image, contentDescription = null,
                contentScale = if (wide) ContentScale.Crop else ContentScale.Fit,
                alignment = if (wide) Alignment.TopCenter else Alignment.Center,
                onSuccess = {
                    val art = it.result.image
                    if (wide && art.height > art.width) portrait = true
                },
                onError = { if (useBackdrop) failedBackdrop = true else failedPoster = true },
                modifier = if (wide) Modifier.fillMaxSize()
                    else Modifier.padding(end = 58.dp).fillMaxWidth(.36f).fillMaxHeight(.86f).clip(RoundedCornerShape(15.dp)),
            )
        }
        if (wide) {
            Box(
                Modifier.matchParentSize().background(MovieTitleShade).background(
                    Brush.verticalGradient(.56f to Color.Transparent, 1f to Color.Black.copy(alpha = .72f)),
                ),
            )
        }
    }
}
