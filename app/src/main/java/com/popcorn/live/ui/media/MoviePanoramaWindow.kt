package com.popcorn.live.ui.media

import androidx.compose.ui.graphics.ImageBitmap
import com.popcorn.live.catalog.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

internal data class MoviePreview(val details: MediaFocusDetails?, val panorama: ImageBitmap? = null)

// Owned by the catalog composition. A neighbor that gains focus keeps its in-flight
// request, but only the current selection can publish a preview.
internal class MoviePanoramaWindow(
    private val scope: CoroutineScope,
    private val loadDetails: suspend (MediaItem) -> MediaFocusDetails?,
    private val loadImage: suspend (String) -> ImageBitmap?,
) {
    private class Request(
        val details: Deferred<MediaFocusDetails?>,
        val image: Deferred<ImageBitmap?>,
    )

    private val requests = mutableMapOf<Int, Request>()

    private fun prepare(movie: MediaItem) = requests.getOrPut(movie.id) {
        val details = scope.async { loadDetails(movie) }
        val image = scope.async {
            details.await()?.backdropUrl?.takeIf { it.isNotBlank() }?.let { loadImage(it) }
        }
        Request(details, image)
    }

    suspend fun focus(
        movie: MediaItem,
        next: MediaItem?,
        previous: MediaItem?,
        display: (MoviePreview) -> Unit,
    ) {
        val neighbors = listOfNotNull(next, previous)
        requests.entries.removeAll { (id, request) ->
            if (id == movie.id || neighbors.any { it.id == id }) return@removeAll false
            request.image.cancel()
            request.details.cancel()
            true
        }
        // Ignore intermediate posters during a held D-pad press, even on a cache hit.
        delay(220)
        val current = prepare(movie)
        val details = current.details.await()
        currentCoroutineContext().ensureActive()
        display(MoviePreview(details))
        val image = current.image.await()
        currentCoroutineContext().ensureActive()
        if (image != null) display(MoviePreview(details, image))

        // Only start speculative work after the selected image has finished loading.
        for (neighbor in neighbors) {
            currentCoroutineContext().ensureActive()
            prepare(neighbor).image.await()
        }
    }
}
