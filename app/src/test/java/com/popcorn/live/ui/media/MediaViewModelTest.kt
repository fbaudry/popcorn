package com.popcorn.live.ui.media

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCatalogStore
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.test.fakeUserLibraryRepository
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.xtream.XtreamSeriesEpisodeDto
import com.popcorn.live.xtream.XtreamAccountResponseDto
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamLiveCategoryDto
import com.popcorn.live.xtream.XtreamLiveStreamDto
import com.popcorn.live.xtream.XtreamMediaCategoryDto
import com.popcorn.live.xtream.XtreamSeriesDto
import com.popcorn.live.xtream.XtreamSeriesInfoResponseDto
import com.popcorn.live.xtream.XtreamVodInfoResponseDto
import com.popcorn.live.xtream.XtreamVodStreamDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.IOException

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
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isLoadingDetails)
            viewModel.clearSeriesSelection()
            pending.complete(detailsFixture())
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.selectedSeries)
            assertNull(viewModel.uiState.value.seriesDetails)
            assertEquals("etoiles", viewModel.uiState.value.searchQuery)
            assertFalse(viewModel.uiState.value.isLoadingDetails)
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
            assertTrue(viewModel.uiState.value.isMoviePreview)
            assertEquals(listOf(first), viewModel.uiState.value.visibleItems)

            roomRead.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isMoviePreview)
            assertEquals(listOf(first, second), viewModel.uiState.value.visibleItems)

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
            store.replaceCatalog(MediaKind.Movies, listOf(category), emptyList(), refreshedAtMillis = 1_000L)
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
            assertFalse(viewModel.uiState.value.isMoviePreview)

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
            assertTrue(viewModel.uiState.value.isMoviePreview)
            assertTrue(viewModel.uiState.value.catalogReadFailed)
            assertNull(viewModel.uiState.value.blockingError)

            viewModel.refresh()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.visibleItems.isEmpty())
            assertFalse(viewModel.uiState.value.isMoviePreview)
            assertFalse(viewModel.uiState.value.catalogReadFailed)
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
                        ),
                    ),
                    store = FakeMediaStore(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            advanceUntilIdle()
            assertEquals(listOf("ES", "FR"), viewModel.uiState.value.languageChoices)
            assertEquals(listOf(1, 2, 3, 4), viewModel.uiState.value.visibleItems.map { it.id })

            viewModel.selectLanguage("FR")
            advanceUntilIdle()
            assertEquals("FR", viewModel.uiState.value.selectedLanguage)
            assertEquals(listOf(1, 2), viewModel.uiState.value.visibleItems.map { it.id })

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
