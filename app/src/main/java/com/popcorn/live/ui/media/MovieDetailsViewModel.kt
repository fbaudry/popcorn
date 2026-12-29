package com.popcorn.live.ui.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieDetails
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MovieDetailsUiState(
    val movie: MediaItem? = null,
    val details: MovieDetails? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val watched: Boolean = false,
    val versions: List<MediaItem> = emptyList(),
)

class MovieDetailsViewModel(
    private val repository: MediaCatalogRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MovieDetailsUiState())
    val uiState: StateFlow<MovieDetailsUiState> = mutableState.asStateFlow()
    private var request: Job? = null
    private var requestId = 0L

    fun selectMovie(movie: MediaItem) {
        if (movie.kind != MediaKind.Movies) return
        load(movie, keepDetails = false)
    }

    fun selectResume(progress: PlaybackProgress) {
        if (progress.kind != LibraryItemKind.Movies) return
        val id = progress.itemId.toIntOrNull() ?: return
        // The stored stream stays playable even if its catalogue row is no longer available.
        selectMovie(
            MediaItem(
                id, MediaKind.Movies, progress.title, categoryId = "", posterUrl = progress.imageUrl,
                plot = null, genre = null, rating = null, releaseDate = null,
                containerExtension = progress.containerExtension, sortOrder = 0,
            ),
        )
    }

    fun retry() {
        mutableState.value.movie?.let { load(it, keepDetails = true) }
    }

    fun onMovieEnded(id: Int) {
        val state = mutableState.value
        if (state.movie?.id == id) mutableState.value = state.copy(watched = true)
    }

    fun clearSelection() {
        requestId++
        request?.cancel()
        request = null
        mutableState.value = MovieDetailsUiState()
    }

    private fun load(movie: MediaItem, keepDetails: Boolean) {
        request?.cancel()
        val id = ++requestId
        mutableState.value = MovieDetailsUiState(
            movie = movie,
            details = mutableState.value.details.takeIf { keepDetails },
            watched = keepDetails && mutableState.value.watched,
            isLoading = true,
        )
        request = viewModelScope.launch {
            try {
                val cached = withContext(dispatcher) { repository.itemIfReadable(MediaKind.Movies, movie.id) }
                val available = cached?.copy(plot = cached.plot ?: movie.plot) ?: movie
                val versions = try {
                    withContext(dispatcher) { repository.moviePages?.editions(movie.id).orEmpty() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
                if (requestId == id) mutableState.value = mutableState.value.copy(movie = available, versions = versions)
                val details = withContext(dispatcher) { repository.movieDetails(available) }
                if (requestId == id) mutableState.value = mutableState.value.copy(details = details, isLoading = false)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                if (requestId == id) mutableState.value = mutableState.value.copy(
                    isLoading = false,
                    error = "Les informations du film sont indisponibles. Tu peux toujours lancer la lecture.",
                )
            }
        }
    }
}
