package com.popcorn.live.ui.live

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveCatalogRepository
import com.popcorn.live.catalog.LiveCatalogStore
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeRepository
import com.popcorn.live.test.fakeUserLibraryRepository
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.xtream.XtreamAccountResponseDto
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamEpgResponseDto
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveViewModelTest {
    @Test
    fun firstPlayableChannelSkipsProviderSectionLabels() {
        val state = LiveUiState(
            visibleChannels = listOf(
                LiveChannel(1, "▬▬ FRANCE ▬▬", "fr", null, "live", null, 0),
                LiveChannel(2, "TF1", "fr", null, "live", null, 1),
                LiveChannel(3, "France 2", "fr", null, "live", null, 2),
            ),
        )

        assertEquals(2, state.firstPlayableChannelId)
    }

    @Test
    fun repeatedPlayerRefreshKeepsTheSameProgrammeRequest() = runTest {
        withMainDispatcher { dispatcher ->
            val categories = listOf(LiveCategory("news", "News", 0))
            val channels = listOf(LiveChannel(1, "One", "news", null, "live", null, 0))
            val response = CompletableDeferred<XtreamEpgResponseDto>()
            var requests = 0
            val api = object : XtreamApi by MirroringXtreamApi(categories, channels) {
                override suspend fun epg(streamId: Int): XtreamEpgResponseDto {
                    requests++
                    return response.await()
                }
            }
            val viewModel = LiveViewModel(
                repository = repositoryWith(categories, channels),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
                programmeRepository = LiveProgrammeRepository(api, dispatcher),
            )
            viewModel.loadProgrammes(1)
            advanceTimeBy(181)
            runCurrent()
            assertTrue(viewModel.programmeGuides.value[1]?.isLoading == true)

            viewModel.loadProgrammes(1)
            advanceTimeBy(181)
            runCurrent()
            assertEquals(1, requests)

            response.complete(XtreamEpgResponseDto())
            advanceUntilIdle()
            assertFalse(viewModel.programmeGuides.value.getValue(1).isLoading)
            assertNotNull(viewModel.programmeGuides.value.getValue(1).refreshedAtMillis)
            assertNull(viewModel.programmeGuides.value.getValue(1).errorMessage)
        }
    }

    @Test
    fun newProgrammeWindowReplacesQueuedWorkWithoutRestartingAnInFlightChannel() = runTest {
        withMainDispatcher { dispatcher ->
            val response = CompletableDeferred<XtreamEpgResponseDto>()
            val dispatched = mutableListOf<Int>()
            val api = object : XtreamApi by MirroringXtreamApi(emptyList(), emptyList()) {
                override suspend fun epg(streamId: Int): XtreamEpgResponseDto {
                    dispatched += streamId
                    return response.await()
                }
            }
            val viewModel = LiveViewModel(
                repository = repositoryWith(emptyList(), emptyList()),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
                programmeRepository = LiveProgrammeRepository(api, dispatcher),
            )

            viewModel.loadProgrammeWindow(listOf(1, 2, 3, 4, 5, 6))
            advanceTimeBy(181)
            assertEquals(listOf(1, 2, 3), dispatched)

            viewModel.loadProgrammeWindow(listOf(3, 7, 7, 8))
            viewModel.loadProgrammes(3)
            advanceTimeBy(181)
            assertEquals(listOf(1, 2, 3), dispatched)

            response.complete(XtreamEpgResponseDto())
            advanceUntilIdle()

            assertEquals(listOf(1, 2, 3, 7, 8), dispatched)
        }
    }

    @Test
    fun searchPreviewRespectsScopeWithoutChangingTheCatalogue() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    listOf(LiveCategory("news", "Infos", 0), LiveCategory("sport", "Sport", 1)),
                    listOf(
                        LiveChannel(1, "France 24", "news", null, "live", null, 0),
                        LiveChannel(2, "Eurosport", "sport", null, "live", null, 1),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            val news = CatalogMenuIds.category("news")
            viewModel.onMenuItemSelected(news)
            advanceUntilIdle()

            assertTrue(viewModel.searchResults("eurosport", news).first().items.isEmpty())
            assertEquals(listOf(2), viewModel.searchResults("eurosport", CatalogMenuIds.ALL).first().items.map { it.streamId })
            assertEquals(news, viewModel.uiState.value.selectedMenuItemId)
            assertEquals("", viewModel.uiState.value.searchQuery)
        }
    }

    @Test
    fun fullCatalogIsVisibleOnStartupWithoutFavorites() = runTest {
        withMainDispatcher { dispatcher ->
            val categories = listOf(
                LiveCategory("news", "News", 0),
                LiveCategory("sports", "Sports", 1),
            )
            val channels = listOf(
                LiveChannel(1, "France 24", "news", null, "live", null, 0),
                LiveChannel(2, "Eurosport", "sports", null, "live", null, 1),
            )
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = categories,
                    channels = channels,
                ),
                userLibraryRepository = fakeUserLibraryRepository(
                    lastPlayback = mapOf(LibraryItemKind.Live to "2"),
                ),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(CatalogMenuIds.FAVORITES, viewModel.uiState.value.menuItems.first().id)
            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.menuItems.last().id)
            assertNull(viewModel.uiState.value.selectedCategoryId)
            assertEquals(listOf("France 24", "Eurosport"), viewModel.uiState.value.visibleChannels.map { it.name })
            assertEquals(channels[1], viewModel.uiState.value.lastLiveChannel)

            viewModel.onMenuItemSelected(CatalogMenuIds.category("news"))
            advanceUntilIdle()

            assertEquals("news", viewModel.uiState.value.selectedCategoryId)
            assertEquals(listOf("France 24"), viewModel.uiState.value.visibleChannels.map { it.name })
            assertEquals(channels[1], viewModel.uiState.value.lastLiveChannel)
        }
    }

    @Test
    fun franceOpensWithOneTilePerChannelAndAllKeepsProviderOrder() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(
                        LiveCategory("sd", "|FR| France HEVC SD", 0),
                        LiveCategory("hd", "|FR| France HD", 1),
                    ),
                    channels = listOf(
                        LiveChannel(1, "Réseau A", "sd", null, "live", null, 0),
                        LiveChannel(2, "Média B", "sd", null, "live", null, 1),
                        LiveChannel(3, "Réseau A", "hd", null, "live", null, 2),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            val france = viewModel.uiState.value
            assertEquals("France", france.menuItems.single { it.id == france.selectedMenuItemId }.title)
            assertEquals(listOf(3, 2), france.visibleChannels.map { it.streamId })
            assertEquals(listOf(3, 1), france.variantsByChannelId.getValue(3).map { it.channel.streamId })

            viewModel.onMenuItemSelected(CatalogMenuIds.ALL)
            advanceUntilIdle()

            assertEquals(listOf(1, 2, 3), viewModel.uiState.value.visibleChannels.map { it.streamId })
            assertTrue(viewModel.uiState.value.variantsByChannelId.isEmpty())
        }
    }

    @Test
    fun searchKeepsSelectedCategoryUntilExplicitlyExpanded() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(
                        LiveCategory("news", "News", 0),
                        LiveCategory("sports", "Sports", 1),
                    ),
                    channels = listOf(
                        LiveChannel(1, "France 24", "news", null, "live", null, 0),
                        LiveChannel(2, "Eurosport", "sports", null, "live", null, 1),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()
            viewModel.onMenuItemSelected(CatalogMenuIds.category("news"))
            advanceUntilIdle()
            viewModel.onSearchChanged("euro")
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.visibleChannels.isEmpty())
            assertEquals("news", viewModel.uiState.value.selectedCategoryId)

            viewModel.searchEverywhere()
            advanceUntilIdle()

            assertEquals(listOf("Eurosport"), viewModel.uiState.value.visibleChannels.map { it.name })
            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(listOf("Eurosport"), viewModel.uiState.value.searchSuggestions)
            assertEquals("euro", viewModel.uiState.value.searchQuery)

            viewModel.onMenuItemSelected(CatalogMenuIds.category("news"))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.visibleChannels.isEmpty())

            viewModel.onSearchChanged("")
            advanceUntilIdle()

            assertEquals(listOf("France 24"), viewModel.uiState.value.visibleChannels.map { it.name })
        }
    }

    @Test
    fun searchSuggestionsComeFromCachedCatalog() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(
                        LiveCategory("news", "News", 0),
                        LiveCategory("sports", "Sports", 1),
                    ),
                    channels = listOf(
                        LiveChannel(1, "France 24", "news", null, "live", null, 0),
                        LiveChannel(2, "France 3", "news", null, "live", null, 1),
                        LiveChannel(3, "Eurosport", "sports", null, "live", null, 2),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(
                    favorites = mapOf(LibraryItemKind.Live to setOf("1", "2", "3")),
                ),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()
            viewModel.onSearchChanged("france")
            advanceUntilIdle()

            assertEquals(
                listOf("France 24", "France 3"),
                viewModel.uiState.value.searchSuggestions,
            )
        }
    }

    @Test
    fun silentRefreshDoesNotSetRefreshingState() = runTest {
        withMainDispatcher { dispatcher ->
            val api = BlockingXtreamApi(
                categories = listOf(LiveCategory("news", "News", 0)),
                channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                blockedRefreshCall = 1,
            )
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(LiveCategory("news", "News", 0)),
                    channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                    api = api,
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            runCurrent()

            assertFalse(viewModel.uiState.value.isRefreshing)

            api.completeBlockedRefresh()
            advanceUntilIdle()
        }
    }

    @Test
    fun manualRefreshSetsRefreshingStateUntilRefreshCompletes() = runTest {
        withMainDispatcher { dispatcher ->
            val api = BlockingXtreamApi(
                categories = listOf(LiveCategory("news", "News", 0)),
                channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                blockedRefreshCall = 2,
            )
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(LiveCategory("news", "News", 0)),
                    channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                    api = api,
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()
            viewModel.refresh()
            runCurrent()

            assertTrue(viewModel.uiState.value.isRefreshing)

            api.completeBlockedRefresh()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isRefreshing)
        }
    }

    @Test
    fun emptyCatalogStopsInitialLoadingAfterSuccessfulRefresh() = runTest {
        withMainDispatcher { dispatcher ->
            val api = BlockingXtreamApi(emptyList(), emptyList(), blockedRefreshCall = 1)
            val viewModel = LiveViewModel(
                repository = repositoryWith(emptyList(), emptyList(), api = api),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            runCurrent()
            assertTrue(viewModel.uiState.value.isInitialCatalogLoading)

            api.completeBlockedRefresh()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isInitialCatalogLoading)
            assertTrue(viewModel.uiState.value.visibleChannels.isEmpty())
            assertNotNull(viewModel.uiState.value.metadata.lastSuccessfulRefreshAt)
        }
    }

    @Test
    fun refreshErrorIsBlockingOnlyWhenCacheIsEmpty() = runTest {
        withMainDispatcher { dispatcher ->
            val cachedViewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(LiveCategory("news", "News", 0)),
                    channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                    api = FailingXtreamApi(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            val emptyViewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = emptyList(),
                    channels = emptyList(),
                    api = FailingXtreamApi(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertNull(cachedViewModel.uiState.value.blockingError)
            assertEquals("network", cachedViewModel.uiState.value.metadata.lastRefreshError)
            assertEquals("network", emptyViewModel.uiState.value.blockingError)
            assertFalse(emptyViewModel.uiState.value.isInitialCatalogLoading)
        }
    }
}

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

private fun repositoryWith(
    categories: List<LiveCategory>,
    channels: List<LiveChannel>,
    metadata: CatalogMetadata = CatalogMetadata(),
    api: XtreamApi = MirroringXtreamApi(categories, channels),
): LiveCatalogRepository =
    LiveCatalogRepository(
        api = api,
        store = FakeLiveCatalogStore(
            initialCategories = categories,
            initialChannels = channels,
            initialMetadata = metadata,
        ),
    )

private class FakeLiveCatalogStore(
    initialCategories: List<LiveCategory> = emptyList(),
    initialChannels: List<LiveChannel> = emptyList(),
    initialMetadata: CatalogMetadata = CatalogMetadata(),
) : LiveCatalogStore {
    override val categories = MutableStateFlow(initialCategories)
    override val channels = MutableStateFlow(initialChannels)
    override val metadata = MutableStateFlow(initialMetadata)

    override suspend fun replaceCatalog(
        categories: List<LiveCategory>,
        channels: List<LiveChannel>,
        refreshedAtMillis: Long,
    ) {
        this.categories.value = categories
        this.channels.value = channels
        metadata.value = CatalogMetadata(lastSuccessfulRefreshAt = refreshedAtMillis)
    }

    override suspend fun recordRefreshError(message: String) {
        metadata.value = metadata.value.copy(lastRefreshError = message)
    }
}

private open class MirroringXtreamApi(
    private val categories: List<LiveCategory>,
    private val channels: List<LiveChannel>,
) : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto = XtreamAccountResponseDto()

    open override suspend fun liveCategories(): List<XtreamLiveCategoryDto> =
        categories.map { category ->
            XtreamLiveCategoryDto(
                categoryId = category.id,
                categoryName = category.name,
            )
        }

    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> =
        channels
            .filter { channel -> categoryId == null || channel.categoryId == categoryId }
            .map { channel ->
                XtreamLiveStreamDto(
                    num = channel.sortOrder,
                    name = channel.name,
                    streamType = channel.streamType,
                    streamId = channel.streamId,
                    streamIcon = channel.streamIcon,
                    added = channel.added,
                    categoryId = channel.categoryId,
                )
            }

    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = emptyList()
    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto = XtreamVodInfoResponseDto()
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = emptyList()
    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto = XtreamSeriesInfoResponseDto()
}

private class BlockingXtreamApi(
    categories: List<LiveCategory>,
    channels: List<LiveChannel>,
    private val blockedRefreshCall: Int,
) : MirroringXtreamApi(categories, channels) {
    private val refreshGate = CompletableDeferred<Unit>()
    private var liveCategoriesCalls = 0

    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> {
        liveCategoriesCalls += 1
        if (liveCategoriesCalls == blockedRefreshCall) {
            refreshGate.await()
        }
        return super.liveCategories()
    }

    fun completeBlockedRefresh() {
        refreshGate.complete(Unit)
    }
}

private class FailingXtreamApi : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto = error("network")
    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> = error("network")
    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> = error("network")
    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = error("network")
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = error("network")
    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto = error("network")
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = error("network")
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = error("network")
    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto = error("network")
}
