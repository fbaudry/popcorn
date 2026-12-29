package com.popcorn.live.ui.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieDetails
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MovieDetailsUiState(
    val movie: MediaItem? = null,
    val details: MovieDetails? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val watched: Boolean = false,
    val versions: List<MediaItem> = emptyList(),
    val related: List<MediaItem> = emptyList(),
    val returningToRelatedId: Int? = null,
)

class MovieDetailsViewModel(
    private val repository: MediaCatalogRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MovieDetailsUiState())
    val uiState: StateFlow<MovieDetailsUiState> = mutableState.asStateFlow()
    private var request: Job? = null
    private var requestId = 0L
    private val previous = ArrayDeque<MovieDetailsUiState>()

    fun selectMovie(movie: MediaItem) {
        if (movie.kind != MediaKind.Movies) return
        val current = mutableState.value
        if (current.related.any { it.id == movie.id }) {
            if (previous.size == 12) previous.removeFirst()
            previous.addLast(current.copy(returningToRelatedId = movie.id))
        } else if (current.versions.none { it.id == movie.id }) {
            previous.clear()
        }
        load(movie, keepDetails = false)
    }

    fun returnFromRelated(): Boolean {
        val saved = previous.removeLastOrNull() ?: return false
        requestId++
        request?.cancel()
        mutableState.value = saved
        if (saved.isLoading) retry()
        return true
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
        previous.clear()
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
            related = if (keepDetails) mutableState.value.related else emptyList(),
            returningToRelatedId = mutableState.value.returningToRelatedId.takeIf { keepDetails },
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
                launch {
                    val related = withContext(dispatcher) { relatedMovies(available, versions) }
                    if (requestId == id) mutableState.value = mutableState.value.copy(related = related)
                }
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

    // Request a single local page, never the details of neighbouring films.
    private suspend fun relatedMovies(movie: MediaItem, editions: List<MediaItem>): List<MediaItem> {
        val pages = repository.moviePages
        val candidates = try {
            val revision = pages?.revisions?.first()
            if (pages != null && revision?.ready == true && movie.categoryId.isNotBlank()) {
                pages.open(MovieScope(revision.number, category = movie.categoryId)).page(null, 0)?.items.orEmpty()
            } else repository.cachedPreview(MediaKind.Movies, 40)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        return selectRelatedMovies(movie, editions, candidates)
    }
}

private fun MediaItem.genreKeys() = genre.orEmpty().split(',', ';', '/', '|')
    .map(CatalogSearchQuery::normalize).filter(String::isNotEmpty).toSet()

internal fun selectRelatedMovies(movie: MediaItem, editions: List<MediaItem>, candidates: List<MediaItem>): List<MediaItem> {
    val genres = movie.genreKeys()
    fun title(item: MediaItem) = CatalogSearchQuery.normalize(
        mediaTitlePresentation(item.name, item.releaseDate).movieTitleWithoutYear(),
    )
    val excluded = editions.mapTo(mutableSetOf(movie.id)) { it.id }
    val seen = mutableSetOf(title(movie))
    val matching = mutableListOf<MediaItem>()
    val category = mutableListOf<MediaItem>()
    for (candidate in candidates) {
        if (candidate.kind != MediaKind.Movies || candidate.id in excluded || !seen.add(title(candidate))) continue
        if (genres.isNotEmpty() && candidate.genreKeys().any(genres::contains)) matching += candidate
        else if (movie.categoryId.isNotBlank() && movie.categoryId == candidate.categoryId) category += candidate
        if (matching.size == 10) break
    }
    return matching.ifEmpty { category }.take(10)
}

internal fun relatedMoviesLabel(movie: MediaItem, first: MediaItem): String =
    if (movie.genreKeys().any(first.genreKeys()::contains)) "Dans le même genre" else "Dans cette rubrique"
