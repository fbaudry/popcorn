package com.popcorn.live.ui.media

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCatalogStore
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieAnchor
import com.popcorn.live.catalog.MovieBrowseSnapshot
import com.popcorn.live.catalog.MovieList
import com.popcorn.live.catalog.MoviePage
import com.popcorn.live.catalog.MoviePages
import com.popcorn.live.catalog.MovieRevision
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.catalog.SeriesPages
import com.popcorn.live.test.fakeUserLibraryRepository
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.xtream.XtreamAccountResponseDto
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamLiveCategoryDto
import com.popcorn.live.xtream.XtreamLiveStreamDto
import com.popcorn.live.xtream.XtreamMediaCategoryDto
import com.popcorn.live.xtream.XtreamSeriesDto
import com.popcorn.live.xtream.XtreamSeriesEpisodeDto
import com.popcorn.live.xtream.XtreamSeriesInfoResponseDto
import com.popcorn.live.xtream.XtreamVodInfoResponseDto
import com.popcorn.live.xtream.XtreamVodStreamDto
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MediaViewModelTest {
    @Test
    fun seriesDetailsSelectSeasonAndReactToReversibleWatchedState() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = seriesViewModel(dispatcher, details = { detailsFixture() })
            advanceUntilIdle()
            viewModel.onSeriesSelected(viewModel.uiState.value.visibleItems.first())
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.seriesViewing.selectedSeason)
            viewModel.setEpisodeWatched("a", true)
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.seriesViewing.selectedSeason)
            viewModel.onSeasonSelected(2)
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.seriesViewing.selectedSeason)
            assertEquals("b", viewModel.uiState.value.seriesViewing.primaryEpisode?.id)
            assertEquals(setOf("a"), viewModel.uiState.value.seriesViewing.watchedEpisodeIds)
            viewModel.setEpisodeWatched("a", false)
            advanceUntilIdle()
            assertEquals("a", viewModel.uiState.value.seriesViewing.primaryEpisode?.id)
            assertEquals(emptySet<String>(), viewModel.uiState.value.seriesViewing.watchedEpisodeIds)
        }
    }

    @Test
    fun abandonedDetailsCannotReopenAfterReturningToSearch() = runTest {
        withMainDispatcher { dispatcher ->
            val pending = CompletableDeferred<XtreamSeriesInfoResponseDto>()
            val viewModel = seriesViewModel(dispatcher, details = { pending.await() })
            advanceUntilIdle()
            viewModel.onSearchChanged("etoiles")
            advanceUntilIdle()
            viewModel.onSeriesSelected(viewModel.uiState.value.visibleItems.first())
            assertEquals(2, viewModel.openSeries.value?.id)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isLoadingDetails)
            viewModel.clearSeriesSelection()
            assertNull(viewModel.openSeries.value)
            pending.complete(detailsFixture())
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.selectedSeries)
            assertNull(viewModel.uiState.value.seriesDetails)
            assertEquals("etoiles", viewModel.uiState.value.searchQuery)
            assertFalse(viewModel.uiState.value.isLoadingDetails)
        }
    }

    @Test
    fun followingEpisodeAcrossSeasonsSetsReturnTargetButBrowsingDoesNotChangeResume() = runTest {
        withMainDispatcher { dispatcher ->
            val progress = PlaybackProgress(LibraryItemKind.Series, "a", "1", "Une histoire", null, "mp4", 90_000, 2_400_000, 1)
            val viewModel = seriesViewModel(
                dispatcher, details = { detailsFixture() },
                library = fakeUserLibraryRepository(progress = mapOf(LibraryItemKind.Series to listOf(progress))),
            )
            advanceUntilIdle()
            viewModel.onSeriesSelected(viewModel.uiState.value.visibleItems.first())
            advanceUntilIdle()
            viewModel.onSeasonSelected(2)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.lastPlayedEpisodeId)
            assertEquals("Reprendre S01 E01", viewModel.uiState.value.seriesViewing.primaryAction)

            val episodes = viewModel.uiState.value.seriesViewing.episodes
            viewModel.onEpisodePlaying(episodes.first())
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.seriesViewing.selectedSeason)
            assertEquals("a", viewModel.uiState.value.lastPlayedEpisodeId)
            viewModel.onEpisodePlaying(episodes.last())
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.seriesViewing.selectedSeason)
            assertEquals("b", viewModel.uiState.value.lastPlayedEpisodeId)

            viewModel.clearSeriesSelection()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.lastPlayedEpisodeId)
        }
    }

    @Test
    fun newerSeriesSelectionWinsAndFailureCanBeRetried() = runTest {
        withMainDispatcher { dispatcher ->
            val pending = CompletableDeferred<XtreamSeriesInfoResponseDto>()
            var failSecond = true
            val viewModel = seriesViewModel(dispatcher, details = { id ->
                if (id == 1) pending.await()
                else if (failSecond) error("Network unavailable") else detailsFixture()
            })
            advanceUntilIdle()
            val items = viewModel.uiState.value.visibleItems
            viewModel.onSeriesSelected(items[0])
            advanceUntilIdle()
            viewModel.onSeriesSelected(items[1])
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.detailsError)
            failSecond = false
            viewModel.retrySeriesDetails()
            pending.complete(detailsFixture())
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.seriesDetails?.seriesId)
            assertEquals(2, viewModel.uiState.value.selectedSeries?.id)
            assertNull(viewModel.uiState.value.detailsError)
            assertFalse(viewModel.uiState.value.isLoadingDetails)
        }
    }

    @Test
    fun resumeMenuGroupsSeriesAndOpensDetailsAtCurrentEpisode() = runTest {
        withMainDispatcher { dispatcher ->
            val old = PlaybackProgress(LibraryItemKind.Series, "a", "1", "Une histoire", null, "mp4", 90_000, 2_400_000, 1)
            val latest = old.copy(itemId = "b", updatedAtMillis = 2)
            val viewModel = seriesViewModel(dispatcher, details = { detailsFixture() },
                library = fakeUserLibraryRepository(progress = mapOf(LibraryItemKind.Series to listOf(old, latest))))
            advanceUntilIdle()
            viewModel.onMenuItemSelected(CatalogMenuIds.RESUME)
            advanceUntilIdle()
            assertEquals(listOf(latest), viewModel.uiState.value.resumeItems)
            viewModel.onSeriesResumeSelected(latest)
            advanceUntilIdle()
            assertEquals("Reprendre S02 E01", viewModel.uiState.value.seriesViewing.primaryAction)
            assertEquals(2, viewModel.uiState.value.seriesViewing.selectedSeason)
        }
    }

    @Test
    fun pendingResumeCanBeDismissedBeforeMissingSeriesStartsPlayback() = runTest {
        withMainDispatcher { dispatcher ->
            val lookup = CompletableDeferred<Unit>()
            val delayedStore = object : MediaCatalogStore by FakeMediaStore() {
                override suspend fun item(kind: MediaKind, id: Int): MediaItem? {
                    lookup.await()
                    return null
                }
            }
            val viewModel = SeriesViewModel(
                MediaCatalogRepository(StaticMediaXtreamApi(), delayedStore),
                fakeUserLibraryRepository(),
                dispatcher,
            )
            val resume = PlaybackProgress(LibraryItemKind.Series, "a", "3", "Une histoire", null, "mp4", 90_000, 2_400_000, 1)
            var playbackStarted = false
            advanceUntilIdle()
            viewModel.onSeriesResumeSelected(resume) { playbackStarted = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isLoadingDetails)
            assertNull(viewModel.uiState.value.selectedSeries)

            viewModel.clearSeriesSelection()
            lookup.complete(Unit)
            advanceUntilIdle()
            assertFalse(playbackStarted)
            assertFalse(viewModel.uiState.value.isLoadingDetails)

            viewModel.onSeriesResumeSelected(resume) { playbackStarted = true }
            advanceUntilIdle()
            assertTrue(playbackStarted)
            assertFalse(viewModel.uiState.value.isLoadingDetails)
        }
    }

    @Test
    fun lateResumeLookupCannotReplaceANewerSelection() = runTest {
        withMainDispatcher { dispatcher ->
            val store = FakeMediaStore()
            val first = MediaItem(1, MediaKind.Series, "Une histoire", "drama", null, null, null, null, null, null, 0)
            val second = first.copy(id = 2, name = "Nouvelle série")
            store.replaceCatalog(MediaKind.Series, emptyList(), listOf(first, second), refreshedAtMillis = 1_000L)
            val lookup = CompletableDeferred<Unit>()
            val delayedStore = object : MediaCatalogStore by store {
                override suspend fun item(kind: MediaKind, id: Int): MediaItem? {
                    if (id != second.id) lookup.await()
                    return store.item(kind, id)
                }
            }
            val viewModel = SeriesViewModel(
                MediaCatalogRepository(StaticMediaXtreamApi(), delayedStore, clock = { 2_000L }),
                fakeUserLibraryRepository(),
                dispatcher,
            )
            val resume = PlaybackProgress(LibraryItemKind.Series, "a", "1", "Une histoire", null, "mp4", 90_000, 2_400_000, 1)
            advanceUntilIdle()
            viewModel.onSeriesResumeSelected(resume)
            advanceUntilIdle()
            viewModel.onSeriesSelected(second)
            advanceUntilIdle()

            lookup.complete(Unit)
            advanceUntilIdle()

            assertEquals(second, viewModel.uiState.value.selectedSeries)
            assertEquals(2, viewModel.uiState.value.seriesDetails?.seriesId)
        }
    }

    @Test
    fun showsCachedMoviesWhileTheFullRoomReadAndNetworkRefreshArePending() = runTest {
        withMainDispatcher { dispatcher ->
            val first = MediaItem(1, MediaKind.Movies, "Film en cache", "movies", null, null, null, null, null, "mp4", 0)
            val second = first.copy(id = 2, name = "Autre film", sortOrder = 1)
            val roomRead = CompletableDeferred<Unit>()
            val network = CompletableDeferred<Unit>()
            val store = FakeMediaStore()
            store.replaceCatalog(MediaKind.Movies, emptyList(), listOf(first, second), refreshedAtMillis = 1_000L)
            val delayedStore = object : MediaCatalogStore by store {
                override suspend fun cachedMoviePreview(limit: Int): List<MediaItem> = listOf(first)

                override fun items(kind: MediaKind) = flow {
                    roomRead.await()
                    emitAll(store.items(kind))
                }
            }
            val api = object : XtreamApi by StaticMediaXtreamApi() {
                override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> {
                    network.await()
                    return listOf(movieDto("Film actualisé", 3))
                }
            }
            val viewModel = MoviesViewModel(
                MediaCatalogRepository(api, delayedStore, clock = { 48 * 60 * 60 * 1000L }),
                fakeUserLibraryRepository(),
                dispatcher,
            )

            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isCatalogPreview)
            assertEquals(listOf(first), viewModel.uiState.value.visibleItems)

            val search = async { viewModel.searchResults("autre", CatalogMenuIds.ALL, null).first() }
            val contextualSearch = async { viewModel.contextualSearchResults("autre", CatalogMenuIds.ALL).first() }
            advanceUntilIdle()
            assertFalse(search.isCompleted)
            assertFalse(contextualSearch.isCompleted)

            roomRead.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isCatalogPreview)
            assertEquals(listOf(first, second), viewModel.uiState.value.visibleItems)
            assertEquals(listOf(second), search.await().items)
            assertEquals(listOf(second), contextualSearch.await().items)

            network.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf("Film actualisé"), viewModel.uiState.value.visibleItems.map { it.name })
        }
    }

    @Test
    fun movieCacheReadFailureShowsRetryAndRecoversAfterRefresh() = runTest {
        withMainDispatcher { dispatcher ->
            val store = FakeMediaStore()
            val category = MediaCategory("movies", "Films", MediaKind.Movies, 0)
            val cached = MediaItem(1, MediaKind.Movies, "Film en cache", "movies", null, null, null, null, null, "mp4", 0)
            store.replaceCatalog(MediaKind.Movies, listOf(category), listOf(cached), refreshedAtMillis = 1_000L)
            var readFailed = true
            val unreadableStore = object : MediaCatalogStore by store {
                override fun items(kind: MediaKind) = flow {
                    if (kind == MediaKind.Movies && readFailed) throw IOException("Movie cache could not be read")
                    emitAll(store.items(kind))
                }

                override suspend fun cachedMoviePreview(limit: Int): List<MediaItem> =
                    items(MediaKind.Movies).first().take(limit)
            }
            val api = object : XtreamApi by StaticMediaXtreamApi() {
                override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> {
                    readFailed = false
                    return listOf(movieDto("Film disponible après réessai", 2))
                }
            }
            val viewModel = MoviesViewModel(
                MediaCatalogRepository(api, unreadableStore, clock = { 2_000L }),
                fakeUserLibraryRepository(),
                dispatcher,
            )

            advanceUntilIdle()
            assertEquals(listOf(category), viewModel.uiState.value.categories)
            assertNotNull(viewModel.uiState.value.blockingError)
            assertFalse(viewModel.uiState.value.isCatalogPreview)

            viewModel.refresh()
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.blockingError)
            assertEquals(listOf(2), viewModel.uiState.value.visibleItems.map { it.id })
        }
    }

    @Test
    fun keepsReadableMoviePreviewUntilFullCatalogRecovers() = runTest {
        withMainDispatcher { dispatcher ->
            val store = FakeMediaStore()
            val preview = MediaItem(1, MediaKind.Movies, "Film en cache", "movies", null, null, null, null, null, "mp4", 0)
            store.replaceCatalog(MediaKind.Movies, emptyList(), listOf(preview), refreshedAtMillis = 1_000L)
            var readFailed = true
            val unreadableStore = object : MediaCatalogStore by store {
                override suspend fun cachedMoviePreview(limit: Int) = listOf(preview)

                override fun items(kind: MediaKind) = flow {
                    if (kind == MediaKind.Movies && readFailed) throw IOException("Movie cache could not be read")
                    emitAll(store.items(kind))
                }
            }
            val api = object : XtreamApi by StaticMediaXtreamApi() {
                override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = emptyList()
                override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> {
                    readFailed = false
                    return emptyList()
                }
            }
            val viewModel = MoviesViewModel(
                MediaCatalogRepository(api, unreadableStore, clock = { 2_000L }),
                fakeUserLibraryRepository(),
                dispatcher,
            )

            advanceUntilIdle()
            assertEquals(listOf(preview), viewModel.uiState.value.visibleItems)
            assertTrue(viewModel.uiState.value.isCatalogPreview)
            assertTrue(viewModel.uiState.value.catalogReadFailed)
            assertNull(viewModel.uiState.value.blockingError)

            val search = async { viewModel.contextualSearchResults("Film", CatalogMenuIds.ALL).first() }
            advanceUntilIdle()
            assertTrue(search.isCompleted)
            assertTrue(search.await().items.isEmpty())
            assertTrue(search.await().readFailed)

            viewModel.refresh()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.visibleItems.isEmpty())
            assertFalse(viewModel.uiState.value.isCatalogPreview)
            assertFalse(viewModel.uiState.value.catalogReadFailed)
            val recovered = viewModel.contextualSearchResults("Film", CatalogMenuIds.ALL).first()
            assertTrue(recovered.items.isEmpty())
            assertFalse(recovered.readFailed)
        }
    }

    @Test
    fun seriesWindowsSurviveDetailsAndOnlyExplicitSearchOrToolsReadAllTitles() = runTest {
        withMainDispatcher { dispatcher ->
            val kind = MediaKind.Series
            val key = "category:02?"
            val categories = listOf(
                MediaCategory("2", "Drame", kind, 0), MediaCategory(key, "", kind, 1),
                MediaCategory("", "Inutilisable", kind, 2),
            )
            val series = (0..199).map { id ->
                val title = if (id == 199 || id == 0) "|ES| Dernier" else "|FR| Série $id"
                MediaItem(id, kind, title, if (id == 0) "2" else key, null, null, "Drame", null, null, null, id)
            }
            val base = FakeMediaStore()
            base.replaceCatalog(kind, categories, series, refreshedAtMillis = 1L)
            var slowReads = 0
            var opened = 0
            val store = object : MediaCatalogStore by base, SeriesPages {
                override fun items(kind: MediaKind) = base.items(kind).also { slowReads++ }
                override suspend fun cachedSeriesPreview(limit: Int) = series.take(limit)
                override suspend fun openSeries(revision: Long, category: String?, favorites: Set<Int>?): MovieList {
                    opened++
                    val rows = series.filter {
                        (category == null || it.categoryId == category) && (favorites == null || it.id in favorites)
                    }
                    return object : MovieList {
                        override val total = rows.size
                        override val approximate = false
                        override suspend fun page(anchor: MovieAnchor?, direction: Int): MoviePage {
                            val start = when {
                                anchor == null -> 0
                                direction > 0 -> anchor.index + 1
                                else -> (anchor.index - 40).coerceAtLeast(0)
                            }
                            val cards = rows.drop(start).take(40)
                            return MoviePage(start, cards, emptyMap(), start > 0, start + cards.size < rows.size)
                        }
                    }
                }
            }
            val firstOpen = CompletableDeferred<Unit>()
            val history = PlaybackProgress(LibraryItemKind.Series, "a", "145", "Une série", null, "mp4", 95_000, 2_400_000, 1)
            val model = SeriesViewModel(
                MediaCatalogRepository(StaticMediaXtreamApi(details = { detailsFixture() }), store, clock = { 2L }),
                fakeUserLibraryRepository(
                    favorites = mapOf(LibraryItemKind.Series to setOf("197")),
                    progress = mapOf(LibraryItemKind.Series to listOf(history, history.copy(itemId = "b", updatedAtMillis = 0))),
                ),
                dispatcher, firstOpen,
            )
            advanceUntilIdle()
            assertTrue(model.uiState.value.isCatalogPreview)
            assertEquals(0, opened)
            val menu = CatalogMenuIds.category(key)
            model.onMenuItemSelected(menu)
            firstOpen.complete(Unit)
            advanceUntilIdle()
            assertEquals(key, model.uiState.value.selectedCategoryId)
            assertEquals(listOf("2", key), model.uiState.value.categories.map { it.id })
            assertEquals("Sans nom", model.uiState.value.menuItems.single { it.id == menu }.title)
            assertEquals(199, model.uiState.value.movieNavigation?.total)
            assertEquals(listOf(history), model.uiState.value.resumeItems)
            assertEquals((1..40).toList(), model.uiState.value.moviePosters.map { it.id })
            repeat(3) {
                val state = model.uiState.value
                state.movieNavigation!!.select(state.moviePosters.lastIndex, 1)
                advanceUntilIdle()
            }
            val grid = model.uiState.value
            assertEquals(40, grid.movieNavigation?.start)
            assertEquals((41..160).toList(), grid.moviePosters.map { it.id })
            model.onSeriesSelected(grid.moviePosters.first { it.id == 145 })
            advanceUntilIdle()
            assertEquals(145, model.uiState.value.selectedSeries?.id)
            assertEquals("a", model.uiState.value.seriesViewing.primaryEpisode?.id)
            model.clearSeriesSelection()
            advanceUntilIdle()
            assertEquals(grid.moviePosters, model.uiState.value.moviePosters)
            assertEquals(1, opened)
            model.selectFavorites()
            advanceUntilIdle()
            assertEquals(listOf(197), model.uiState.value.visibleItems.map { it.id })
            model.onMenuItemSelected(menu)
            advanceUntilIdle()
            assertEquals(0, slowReads)
            assertEquals(listOf(199), model.contextualSearchResults("dernier", menu).first().items.map { it.id })
            model.prepareBrowseOptions()
            advanceUntilIdle()
            assertEquals(listOf("ES", "FR"), model.uiState.value.languageChoices)
            model.selectLanguage("ES")
            advanceUntilIdle()
            assertEquals(listOf(199), model.uiState.value.visibleItems.map { it.id })
            model.finishBrowseOptions()
            model.selectLanguage(null)
            advanceUntilIdle()
            assertEquals(199, model.uiState.value.movieNavigation?.total)
        }
    }

    @Test
    fun largePagedPreviewCompletesBeforeOkWithoutRebuildingTheLegacyIndex() = runTest {
        withMainDispatcher { dispatcher ->
            val movies = List(78_793) { id ->
                MediaItem(
                    id, MediaKind.Movies, "Le Titre ${78_793 - id} (2024) - VF", "a", null, null,
                    "Drame", null, "2024", "mp4", id,
                )
            }
            val base = FakeMediaStore()
            base.replaceCatalog(MediaKind.Movies, emptyList(), movies, 1L)
            var slowReads = 0
            var previews = 0
            val finishIndex = CompletableDeferred<Unit>()
            val store = object : MediaCatalogStore by base, MoviePages {
                override val revisions = flowOf(MovieRevision(1, ready = true, hasCache = true))
                override suspend fun prepareMovies() = Unit
                override suspend fun languages() = emptyList<String>()
                override suspend fun inLanguage(code: String, ids: List<Int>) = emptySet<Int>()
                override suspend fun editions(id: Int) = emptyList<MediaItem>()
                override fun items(kind: MediaKind) = base.items(kind).also { slowReads++ }
                override suspend fun initialAlphabeticalPage(revision: Long): MoviePage {
                    previews++
                    return MoviePage(0, movies.takeLast(40).reversed(), emptyMap(), previous = false, next = true)
                }
                override suspend fun browseSnapshot(scope: MovieScope): MovieBrowseSnapshot {
                    finishIndex.await()
                    return MovieBrowseSnapshot(
                        movies, emptyMap(), movies.associate { it.id to "le titre ${78_793 - it.id}" },
                    )
                }
                override suspend fun open(scope: MovieScope) = object : MovieList {
                    override val total = movies.size
                    override val approximate = false
                    override suspend fun page(anchor: MovieAnchor?, direction: Int) =
                        MoviePage(0, movies.take(40), emptyMap(), previous = false, next = true)
                }
            }
            val model = MoviesViewModel(
                MediaCatalogRepository(StaticMediaXtreamApi(), store, clock = { 2L }),
                fakeUserLibraryRepository(), dispatcher,
            )
            advanceUntilIdle()
            assertEquals(40, model.uiState.value.moviePosters.size)
            model.prepareBrowseOptions()
            advanceUntilIdle()
            assertEquals(0, previews)
            model.setBrowseOptions(MediaBrowseOptions(order = MediaBrowseOrder.Title))
            advanceUntilIdle()
            val early = model.uiState.value
            assertEquals(1, previews)
            assertEquals(78_793, early.movieNavigation?.total)
            assertEquals(40, early.moviePosters.size)
            assertEquals(78_792, early.moviePosters.first().id)
            assertNull(early.browseFacets)
            model.setBrowseOptions(MediaBrowseOptions())
            advanceUntilIdle()
            assertEquals(0, model.uiState.value.moviePosters.first().id)
            model.setBrowseOptions(MediaBrowseOptions(order = MediaBrowseOrder.Title))
            advanceUntilIdle()
            finishIndex.complete(Unit)
            advanceUntilIdle()
            val preview = model.uiState.value
            assertEquals(early.moviePosters, preview.moviePosters.take(40))
            assertEquals(MediaBrowseOrder.Title, preview.browseOptions.order)
            assertEquals(78_793, preview.moviePosters.size)
            assertEquals(78_792, preview.moviePosters.first().id)
            assertEquals(mapOf("T" to 0), preview.browseFacets?.letterPositions)
            assertEquals(0, slowReads)
            model.setBrowseOptions(MediaBrowseOptions())
            model.finishBrowseOptions()
            advanceUntilIdle()
            assertEquals(40, model.uiState.value.moviePosters.size)
        }
    }

    @Test
    fun fullMovieCatalogIsVisibleWithoutFavorites() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = MoviesViewModel(
                repository = MediaCatalogRepository(
                    api = StaticMediaXtreamApi(
                        movies = listOf(movieDto("Premier film", 1), movieDto("Second film", 2)),
                    ),
                    store = FakeMediaStore(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.menuItems.first().id)
            assertEquals(listOf(1, 2), viewModel.uiState.value.visibleItems.map { it.id })
        }
    }

    @Test
    fun unseenMoviesRespectCompletionsInTheActiveSession() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = MoviesViewModel(
                repository = MediaCatalogRepository(
                    api = StaticMediaXtreamApi(
                        movies = listOf(movieDto("Premier film", 1), movieDto("Second film", 2)),
                    ),
                    store = FakeMediaStore(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            viewModel.prepareBrowseOptions()
            viewModel.onMovieEnded(1)
            viewModel.setBrowseOptions(MediaBrowseOptions(unseen = true))
            advanceUntilIdle()
            assertEquals(listOf(2), viewModel.uiState.value.moviePosters.map { it.id })
            viewModel.setBrowseOptions(MediaBrowseOptions())
            viewModel.finishBrowseOptions()
            advanceUntilIdle()
            assertEquals(listOf(1, 2), viewModel.uiState.value.moviePosters.map { it.id })
            assertNull(viewModel.uiState.value.browseFacets)
        }
    }

    @Test
    fun seriesSearchCanExplicitlyExpandFromCategoryFavoritesAndResumeFilters() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = seriesViewModel(dispatcher)
            advanceUntilIdle()

            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(listOf(1, 2, 3), viewModel.uiState.value.visibleItems.map { it.id })

            for (menuId in listOf(CatalogMenuIds.category("drama"), CatalogMenuIds.FAVORITES, CatalogMenuIds.RESUME)) {
                viewModel.onMenuItemSelected(menuId)
                advanceUntilIdle()
                viewModel.onSearchChanged("NOUVELLE etoiles")
                advanceUntilIdle()

                assertEquals(menuId, viewModel.uiState.value.selectedMenuItemId)
                assertEquals(
                    if (menuId == CatalogMenuIds.category("drama")) listOf(3) else emptyList<Int>(),
                    viewModel.uiState.value.visibleItems.map { it.id },
                )

                viewModel.searchEverywhere()
                advanceUntilIdle()

                assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
                assertNull(viewModel.uiState.value.selectedCategoryId)
                assertEquals(listOf(2, 3), viewModel.uiState.value.visibleItems.map { it.id })
                assertEquals("NOUVELLE etoiles", viewModel.uiState.value.searchQuery)
                assertEquals(
                    listOf("Étoiles : l’aube nouvelle", "Étoiles - nouvelle saison"),
                    viewModel.uiState.value.searchSuggestions,
                )
            }
        }
    }

    @Test
    fun menuSelectionKeepsFilteringAfterSearchEditsAndClear() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = seriesViewModel(dispatcher)
            advanceUntilIdle()
            viewModel.onSearchChanged("etoiles")
            advanceUntilIdle()

            viewModel.onMenuItemSelected(CatalogMenuIds.category("fantasy"))
            advanceUntilIdle()

            assertEquals("fantasy", viewModel.uiState.value.selectedCategoryId)
            assertEquals(listOf(2), viewModel.uiState.value.visibleItems.map { it.id })

            viewModel.onSearchChanged("etoiles nouvelle")
            advanceUntilIdle()

            assertEquals("fantasy", viewModel.uiState.value.selectedCategoryId)
            assertEquals(listOf(2), viewModel.uiState.value.visibleItems.map { it.id })

            viewModel.onSearchChanged("")
            advanceUntilIdle()

            assertEquals(listOf(2), viewModel.uiState.value.visibleItems.map { it.id })
            assertEquals(emptyList<String>(), viewModel.uiState.value.searchSuggestions)
        }
    }

    @Test
    fun clearingAQueryKeepsAnExplicitlyChosenCategory() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = seriesViewModel(dispatcher)
            advanceUntilIdle()
            viewModel.onSearchChanged("no match")
            viewModel.onMenuItemSelected(CatalogMenuIds.category("fantasy"))
            advanceUntilIdle()

            viewModel.onSearchChanged("")
            advanceUntilIdle()

            assertEquals("fantasy", viewModel.uiState.value.selectedCategoryId)
            assertEquals(listOf(2), viewModel.uiState.value.visibleItems.map { it.id })
        }
    }

    @Test
    fun missingCategoryFallsBackToFullCatalog() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = seriesViewModel(dispatcher)
            advanceUntilIdle()
            viewModel.onMenuItemSelected(CatalogMenuIds.category("removed"))
            advanceUntilIdle()

            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(listOf(1, 2, 3), viewModel.uiState.value.visibleItems.map { it.id })
        }
    }

    @Test
    fun startingASearchClosesSeriesDetailsToShowResults() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = seriesViewModel(dispatcher)
            advanceUntilIdle()
            viewModel.onSeriesSelected(viewModel.uiState.value.visibleItems.first())
            advanceUntilIdle()

            assertNotNull(viewModel.uiState.value.selectedSeries)

            viewModel.onSearchChanged("etoiles")
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.selectedSeries)
            assertNull(viewModel.uiState.value.seriesDetails)
            assertEquals(listOf(2, 3), viewModel.uiState.value.visibleItems.map { it.id })
        }
    }

    @Test
    fun movieVersionsKeepDistinctIdsAndNeverOfferAnUndatedHomonymOrARemake() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = MoviesViewModel(
                repository = MediaCatalogRepository(
                    api = StaticMediaXtreamApi(
                        movies = listOf(
                            movieDto("|FR| Le départ (2023) VFF", 1),
                            movieDto("|FR| Le départ 2023 VFQ", 2),
                            movieDto("|FR| Le départ (1993) VFF", 3),
                            movieDto("|ES| Le départ", 4),
                            movieDto("|FR| Le départ", 5),
                            movieDto("|FR| Blade Runner 2049 VFF", 6),
                            movieDto("|FR| Blade Runner 2049 VFQ", 7),
                            movieDto("|FR| 1917 (2019) VFF", 8),
                            movieDto("|FR| 1917 (2019) VFQ", 9),
                            movieDto("|FR| 1917 (2022) VFQ", 10),
                            movieDto("|ES| Wonka", 11),
                            movieDto("|DE| Wonka (2023)", 12),
                            movieDto("|FR| Wonka 2023 FHD MULTI VFF", 13),
                            movieDto("|FR| Wonka 2023 FHD MULTI VFQ", 14),
                            movieDto("|PT| Wonka (2023) VP", 15),
                        ),
                    ),
                    store = FakeMediaStore(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(
                    favorites = mapOf(LibraryItemKind.Movies to setOf("2", "4")),
                ),
                dispatcher = dispatcher,
            )
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertEquals((1..15).toList(), state.visibleItems.map { it.id })
            val wonka = listOf(11, 12, 13, 14, 15)
            assertEquals(
                mapOf(
                    1 to listOf(1, 2), 2 to listOf(1, 2), 8 to listOf(8, 9), 9 to listOf(8, 9),
                    11 to wonka, 12 to wonka, 13 to wonka, 14 to wonka, 15 to wonka,
                ),
                state.movieVersions.mapValues { it.value.map { movie -> movie.id } },
            )
            assertEquals(listOf(1, 3, 4, 5, 6, 7, 8, 10, 11), state.moviePosters.map { it.id })
            assertEquals(wonka, viewModel.searchResults("Wonka", CatalogMenuIds.ALL, null).first().items.map { it.id })

            viewModel.selectFavorites()
            advanceUntilIdle()
            assertEquals(listOf(2, 4), viewModel.uiState.value.moviePosters.map { it.id })
            viewModel.selectLanguage("FR")
            advanceUntilIdle()
            assertEquals(listOf(2), viewModel.uiState.value.moviePosters.map { it.id })
            viewModel.onMenuItemSelected(CatalogMenuIds.ALL)
            advanceUntilIdle()
            assertEquals(listOf(1, 3, 5, 6, 7, 8, 10, 13), viewModel.uiState.value.moviePosters.map { it.id })
        }
    }

    @Test
    fun languageFilterUsesProviderLabelsAndKeepsUnlabelledMoviesInTheFullCatalog() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = MoviesViewModel(
                repository = MediaCatalogRepository(
                    api = StaticMediaXtreamApi(
                        movies = listOf(
                            movieDto("|FR| Le départ", 1),
                            movieDto("Le retour VF", 2),
                            movieDto("|ES| El regreso", 3),
                            movieDto("La nuit", 4),
                            movieDto("Le départ 4K MULTI", 5),
                            movieDto("Le départ VFQ", 6),
                            movieDto("|VFF| Le départ", 7),
                        ),
                    ),
                    store = FakeMediaStore(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            advanceUntilIdle()
            assertEquals(listOf("ES", "FR", "MULTI"), viewModel.uiState.value.languageChoices)
            assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), viewModel.uiState.value.visibleItems.map { it.id })

            viewModel.selectLanguage("FR")
            advanceUntilIdle()
            assertEquals("FR", viewModel.uiState.value.selectedLanguage)
            assertEquals(listOf(1, 2, 6, 7), viewModel.uiState.value.visibleItems.map { it.id })

            viewModel.onSearchChanged("regreso")
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.visibleItems.isEmpty())

            viewModel.searchEverywhere()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.selectedLanguage)
            assertEquals("regreso", viewModel.uiState.value.searchQuery)
            assertEquals(listOf(3), viewModel.uiState.value.visibleItems.map { it.id })
        }
    }

    @Test
    fun searchSuggestionsComeFromCachedMediaCatalog() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = MoviesViewModel(
                repository = MediaCatalogRepository(
                    api = StaticMediaXtreamApi(
                        movies = listOf(
                            movieDto("Canal Movie", 1),
                            movieDto("Canal Premiere", 2),
                            movieDto("Another Film", 3),
                        ),
                    ),
                    store = FakeMediaStore(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(
                    favorites = mapOf(LibraryItemKind.Movies to setOf("1", "2", "3")),
                ),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()
            viewModel.onSearchChanged("canal")
            advanceUntilIdle()

            assertEquals(
                listOf("Canal Movie", "Canal Premiere"),
                viewModel.uiState.value.searchSuggestions,
            )
        }
    }
}

private fun seriesViewModel(
    dispatcher: TestDispatcher,
    details: suspend (Int) -> XtreamSeriesInfoResponseDto = { XtreamSeriesInfoResponseDto() },
    library: UserLibraryRepository = fakeUserLibraryRepository(),
) = SeriesViewModel(
    repository = MediaCatalogRepository(
        api = StaticMediaXtreamApi(
            details = details,
            seriesItems = listOf(
                seriesDto("Autre histoire", 1, "drama"),
                seriesDto("Étoiles : l’aube nouvelle", 2, "fantasy"),
                seriesDto("Étoiles - nouvelle saison", 3, "drama"),
            ),
        ),
        store = FakeMediaStore(),
    ),
    userLibraryRepository = library,
    dispatcher = dispatcher,
)

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.withMainDispatcher(
    block: suspend TestScope.(TestDispatcher) -> Unit,
) {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
        block(dispatcher)
    } finally {
        Dispatchers.resetMain()
    }
}

private class FakeMediaStore : MediaCatalogStore {
    private val movieCategories = MutableStateFlow<List<MediaCategory>>(emptyList())
    private val seriesCategories = MutableStateFlow<List<MediaCategory>>(emptyList())
    private val movieItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val seriesItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val movieMetadata = MutableStateFlow(CatalogMetadata())
    private val seriesMetadata = MutableStateFlow(CatalogMetadata())

    override fun categories(kind: MediaKind) = when (kind) {
        MediaKind.Movies -> movieCategories
        MediaKind.Series -> seriesCategories
    }

    override fun items(kind: MediaKind) = when (kind) {
        MediaKind.Movies -> movieItems
        MediaKind.Series -> seriesItems
    }

    override fun metadata(kind: MediaKind) = when (kind) {
        MediaKind.Movies -> movieMetadata
        MediaKind.Series -> seriesMetadata
    }

    override suspend fun replaceCatalog(
        kind: MediaKind,
        categories: List<MediaCategory>,
        items: List<MediaItem>,
        refreshedAtMillis: Long,
    ) {
        when (kind) {
            MediaKind.Movies -> {
                movieCategories.value = categories
                movieItems.value = items
                movieMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = refreshedAtMillis)
            }
            MediaKind.Series -> {
                seriesCategories.value = categories
                seriesItems.value = items
                seriesMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = refreshedAtMillis)
            }
        }
    }

    override suspend fun recordRefreshError(kind: MediaKind, message: String) {
        when (kind) {
            MediaKind.Movies -> movieMetadata.value = movieMetadata.value.copy(lastRefreshError = message)
            MediaKind.Series -> seriesMetadata.value = seriesMetadata.value.copy(lastRefreshError = message)
        }
    }
}

private class StaticMediaXtreamApi(
    private val movies: List<XtreamVodStreamDto> = emptyList(),
    private val seriesItems: List<XtreamSeriesDto> = emptyList(),
    private val details: suspend (Int) -> XtreamSeriesInfoResponseDto = { XtreamSeriesInfoResponseDto() },
) : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto = XtreamAccountResponseDto()
    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> = emptyList()
    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> = emptyList()
    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> =
        listOf(XtreamMediaCategoryDto(categoryId = "movies", categoryName = "Movies"))
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = movies
    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto = XtreamVodInfoResponseDto()
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = listOf(
        XtreamMediaCategoryDto(categoryId = "drama", categoryName = "Drame"),
        XtreamMediaCategoryDto(categoryId = "fantasy", categoryName = "Fantaisie"),
    )
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = seriesItems
    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto = details(seriesId)
}

private fun movieDto(name: String, streamId: Int) = XtreamVodStreamDto(
    name = name,
    streamId = streamId,
    categoryId = JsonPrimitive("movies"),
    containerExtension = "mp4",
)

private fun seriesDto(name: String, seriesId: Int, categoryId: String) = XtreamSeriesDto(
    name = name,
    seriesId = seriesId,
    categoryId = JsonPrimitive(categoryId),
)

private fun detailsFixture() = XtreamSeriesInfoResponseDto(episodes = mapOf(
    "1" to listOf(XtreamSeriesEpisodeDto(id = JsonPrimitive("a"), title = "Le départ", episodeNumber = JsonPrimitive(1))),
    "2" to listOf(XtreamSeriesEpisodeDto(id = JsonPrimitive("b"), title = "Le retour", episodeNumber = JsonPrimitive(1))),
))
