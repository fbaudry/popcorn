package com.popcorn.live.ui.media

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCatalogStore
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.xtream.XtreamAccountResponseDto
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamLiveCategoryDto
import com.popcorn.live.xtream.XtreamLiveStreamDto
import com.popcorn.live.xtream.XtreamMediaCategoryDto
import com.popcorn.live.xtream.XtreamSeriesDto
import com.popcorn.live.xtream.XtreamSeriesInfoResponseDto
import com.popcorn.live.xtream.XtreamVodInfoDto
import com.popcorn.live.xtream.XtreamVodInfoResponseDto
import com.popcorn.live.xtream.XtreamVodStreamDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MovieDetailsViewModelTest {
    @Test
    fun relatedMoviesUseSharedGenresExcludeEditionsAndRestoreWithoutAnotherProviderRequest() = runTest {
        withDispatcher { dispatcher ->
            val start = movie(1).copy(name = "Départ", genre = "Comédie / Famille")
            val next = movie(2).copy(name = "Destination", genre = "Famille, Aventure")
            val other = movie(3).copy(name = "Rentrée", genre = "COMEDIE")
            val rows = listOf(start, movie(9).copy(name = "Départ VFQ", genre = "Comédie"),
                movie(4).copy(genre = "Thriller"), next, other, next.copy(id = 5))
            val calls = mutableListOf<Int>()
            val api = MovieDetailsApi { id -> calls += id; details("Film $id") }
            val repo = MediaCatalogRepository(api, EmptyMovieDetailsStore(rows))
            val viewModel = MovieDetailsViewModel(repo, dispatcher)
            viewModel.selectMovie(start)
            advanceUntilIdle()
            assertEquals(listOf(next, other), viewModel.uiState.value.related)
            assertEquals("Dans le même genre", relatedMoviesLabel(start, next))
            assertEquals(listOf(1), calls)
            viewModel.selectMovie(other)
            advanceUntilIdle()
            assertTrue(viewModel.returnFromRelated())
            assertEquals(start.id, viewModel.uiState.value.movie?.id)
            assertEquals(other.id, viewModel.uiState.value.returningToRelatedId)
            assertEquals(listOf(1, 3), calls)
            assertFalse(viewModel.returnFromRelated())
            viewModel.selectMovie(next)
            advanceUntilIdle()
            viewModel.clearSelection()
            assertFalse(viewModel.returnFromRelated())
        }
    }

    @Test
    fun missingGenreUsesOnlyRealSameCategoryFilmsAndDoesNotInventAGenre() {
        val start = movie(1)
        val candidate = movie(2).copy(name = "Autre film")
        val unrelated = movie(3).copy(name = "Ailleurs", categoryId = "20")
        val rows = listOf(start, candidate, unrelated, candidate.copy(id = 4, kind = MediaKind.Series))
        assertEquals(listOf(candidate), selectRelatedMovies(start, emptyList(), rows))
        assertEquals("Dans cette rubrique", relatedMoviesLabel(start, candidate))
        assertTrue(selectRelatedMovies(start, listOf(candidate), rows).isEmpty())
    }

    @Test
    fun resumeOpensTheExactEditionEvenWhenItHasLeftTheCatalogue() = runTest {
        withDispatcher { dispatcher ->
            val viewModel = viewModel(dispatcher) { id ->
                assertEquals(43, id)
                error("Unavailable")
            }
            viewModel.selectResume(
                PlaybackProgress(LibraryItemKind.Movies, "43", null, "Un voyage VFQ", "poster", "mkv", 60_000L, 0L, 1L),
            )
            advanceUntilIdle()

            assertEquals(
                MediaItem(43, MediaKind.Movies, "Un voyage VFQ", "", "poster", null, null, null, null, "mkv", 0),
                viewModel.uiState.value.movie,
            )
            assertNotNull(viewModel.uiState.value.error)
        }
    }

    @Test
    fun replayRemainsOnTheCompletedEditionWhileDetailsArrive() = runTest {
        withDispatcher { dispatcher ->
            val pending = CompletableDeferred<XtreamVodInfoResponseDto>()
            val viewModel = viewModel(dispatcher) { pending.await() }
            viewModel.selectMovie(movie(42))
            viewModel.onMovieEnded(42)
            pending.complete(details("Les voyageurs"))
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.watched)
            viewModel.selectMovie(movie(43))
            viewModel.onMovieEnded(42)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.watched)
        }
    }

    @Test
    fun movieIsImmediatelyAvailableWhileDetailsLoad() = runTest {
        withDispatcher { dispatcher ->
            val pending = CompletableDeferred<XtreamVodInfoResponseDto>()
            val viewModel = viewModel(dispatcher) { pending.await() }
            viewModel.selectMovie(movie(42))
            assertEquals(42, viewModel.uiState.value.movie?.id)
            assertTrue(viewModel.uiState.value.isLoading)
            pending.complete(details("Les voyageurs"))
            advanceUntilIdle()
            assertEquals("Les voyageurs", viewModel.uiState.value.details?.movie?.name)
            assertFalse(viewModel.uiState.value.isLoading)
            assertNull(viewModel.uiState.value.error)
        }
    }

    @Test
    fun retryPreservesPlayableSelectionAndDoesNotExposeProviderErrors() = runTest {
        withDispatcher { dispatcher ->
            var shouldFail = true
            val viewModel = viewModel(dispatcher) {
                if (shouldFail) error("Private provider error: https://example.test/secret-path")
                details("Les voyageurs")
            }
            viewModel.selectMovie(movie(42))
            advanceUntilIdle()
            assertEquals(42, viewModel.uiState.value.movie?.id)
            assertNotNull(viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.error.orEmpty().contains("secret-path"))
            assertFalse(viewModel.uiState.value.isLoading)
            shouldFail = false
            viewModel.retry()
            advanceUntilIdle()
            assertEquals("Les voyageurs", viewModel.uiState.value.details?.movie?.name)
            assertNull(viewModel.uiState.value.error)
        }
    }

    @Test
    fun lateDetailsCannotOverwriteTheNewSelection() = runTest {
        withDispatcher { dispatcher ->
            val old = CompletableDeferred<XtreamVodInfoResponseDto>()
            val viewModel = viewModel(dispatcher) { id ->
                if (id == 1) withContext(NonCancellable) { old.await() } else details("Le retour")
            }
            viewModel.selectMovie(movie(1))
            runCurrent()
            viewModel.selectMovie(movie(2))
            runCurrent()
            old.complete(details("Une ancienne sélection"))
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.movie?.id)
            assertEquals("Le retour", viewModel.uiState.value.details?.movie?.name)
        }
    }

    @Test
    fun returningToTheCatalogInvalidatesPendingDetails() = runTest {
        withDispatcher { dispatcher ->
            val pending = CompletableDeferred<XtreamVodInfoResponseDto>()
            val viewModel = viewModel(dispatcher) { withContext(NonCancellable) { pending.await() } }
            viewModel.selectMovie(movie(42))
            runCurrent()
            viewModel.clearSelection()
            pending.complete(details("Les voyageurs"))
            advanceUntilIdle()
            assertEquals(MovieDetailsUiState(), viewModel.uiState.value)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.withDispatcher(block: suspend TestScope.(TestDispatcher) -> Unit) {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try { block(dispatcher) } finally { Dispatchers.resetMain() }
}

private fun viewModel(dispatcher: TestDispatcher, load: suspend (Int) -> XtreamVodInfoResponseDto) =
    MovieDetailsViewModel(MediaCatalogRepository(MovieDetailsApi(load), EmptyMovieDetailsStore()), dispatcher)

private fun movie(id: Int) = MediaItem(id, MediaKind.Movies, "Un voyage", "10", null, null, null, null, null, "mp4", 0)
private fun details(title: String) = XtreamVodInfoResponseDto(info = XtreamVodInfoDto(name = title))

private class EmptyMovieDetailsStore(private val rows: List<MediaItem> = emptyList()) : MediaCatalogStore {
    override fun categories(kind: MediaKind): Flow<List<MediaCategory>> = flowOf(emptyList())
    override fun items(kind: MediaKind): Flow<List<MediaItem>> = flowOf(rows)
    override fun metadata(kind: MediaKind): Flow<CatalogMetadata> = flowOf(CatalogMetadata())
    override suspend fun replaceCatalog(kind: MediaKind, categories: List<MediaCategory>, items: List<MediaItem>, refreshedAtMillis: Long) = Unit
    override suspend fun recordRefreshError(kind: MediaKind, message: String) = Unit
}

private class MovieDetailsApi(private val load: suspend (Int) -> XtreamVodInfoResponseDto) : XtreamApi {
    override suspend fun account() = XtreamAccountResponseDto()
    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> = emptyList()
    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> = emptyList()
    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = emptyList()
    override suspend fun vodInfo(vodId: Int) = load(vodId)
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = emptyList()
    override suspend fun seriesInfo(seriesId: Int) = XtreamSeriesInfoResponseDto()
}
