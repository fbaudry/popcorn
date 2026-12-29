package com.popcorn.live.ui.media

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MoviePanoramaWindowTest {
    @Test
    fun showsTheSelectionBeforeLoadingOneNeighborAtATime() = runTest {
        val selectedImage = CompletableDeferred<Unit>()
        val nextImage = CompletableDeferred<Unit>()
        val requests = mutableListOf<String>()
        val displayed = mutableListOf<MoviePreview>()
        val window = MoviePanoramaWindow(
            scope = this,
            loadDetails = { movie ->
                requests += "details-${movie.id}"
                MediaFocusDetails(movie.name, null, null, "image-${movie.id}")
            },
            loadImage = { url ->
                requests += url
                if (url == "image-2") selectedImage.await()
                if (url == "image-3") nextImage.await()
                null
            },
        )

        launch { window.focus(movie(2), next = movie(3), previous = movie(1)) { displayed += it } }
        advanceUntilIdle()
        val expected = MoviePreview(MediaFocusDetails("Film 2", null, null, "image-2"))
        assertEquals(listOf(expected), displayed)
        assertEquals(listOf("details-2", "image-2"), requests)

        selectedImage.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("details-2", "image-2", "details-3", "image-3"), requests)

        nextImage.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("details-2", "image-2", "details-3", "image-3", "details-1", "image-1"), requests)
        assertEquals(listOf(expected), displayed)
    }

    @Test
    fun movingOntoAnInFlightNeighborReusesItsRequestAndUpdatesTheWindow() = runTest {
        val neighborImage = CompletableDeferred<Unit>()
        val details = mutableListOf<Int>()
        val images = mutableListOf<String>()
        val displayed = mutableListOf<MoviePreview>()
        val window = MoviePanoramaWindow(
            scope = this,
            loadDetails = { movie ->
                details += movie.id
                MediaFocusDetails(movie.name, null, null, "image-${movie.id}")
            },
            loadImage = { url ->
                images += url
                if (url == "image-3") neighborImage.await()
                null
            },
        )

        val first = launch { window.focus(movie(2), next = movie(3), previous = movie(1)) { displayed += it } }
        advanceUntilIdle()
        assertEquals(listOf("image-2", "image-3"), images)
        first.cancelAndJoin()
        launch { window.focus(movie(3), next = movie(4), previous = movie(2)) { displayed += it } }
        advanceUntilIdle()
        assertEquals(listOf("image-2", "image-3"), images)

        neighborImage.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(2, 3, 4), details)
        assertEquals(listOf("image-2", "image-3", "image-4"), images)
        assertEquals(
            listOf(
                MoviePreview(MediaFocusDetails("Film 2", null, null, "image-2")),
                MoviePreview(MediaFocusDetails("Film 3", null, null, "image-3")),
            ),
            displayed,
        )
    }

    @Test
    fun rapidNavigationSkipsIntermediateMoviesAndLateResultsCannotReplaceTheSelectionWithoutArtwork() = runTest {
        val lateDetails = CompletableDeferred<MediaFocusDetails>()
        val details = mutableListOf<Int>()
        val images = mutableListOf<String>()
        val displayed = mutableListOf<MoviePreview>()
        val current = MediaFocusDetails("Film 4", null, null, null)
        val window = MoviePanoramaWindow(
            scope = this,
            loadDetails = { movie ->
                details += movie.id
                when (movie.id) {
                    1 -> withContext(NonCancellable) { lateDetails.await() }
                    4 -> current
                    else -> MediaFocusDetails(movie.name, null, null, "image-${movie.id}")
                }
            },
            loadImage = { url ->
                images += url
                null
            },
        )

        val first = launch { window.focus(movie(1), next = movie(2), previous = null) { displayed += it } }
        advanceUntilIdle()
        first.cancelAndJoin()
        val intermediate = launch { window.focus(movie(2), next = movie(3), previous = movie(1)) { displayed += it } }
        runCurrent()
        intermediate.cancelAndJoin()
        window.focus(movie(4), next = null, previous = movie(3)) { displayed += it }
        lateDetails.complete(MediaFocusDetails("Film 1", null, null, "image-1"))
        advanceUntilIdle()

        assertEquals(listOf(1, 4, 3), details)
        assertEquals(listOf("image-3"), images)
        assertEquals(listOf(MoviePreview(current)), displayed)
    }

    private fun movie(id: Int) = MediaItem(id, MediaKind.Movies, "Film $id", "films", null, null, null, null, null, "mp4", id)
}
