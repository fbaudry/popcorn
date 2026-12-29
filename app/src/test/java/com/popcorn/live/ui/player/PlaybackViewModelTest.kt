package com.popcorn.live.ui.player

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaCatalogStore
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.user.UserLibraryStore
import com.popcorn.live.xtream.OkHttpXtreamApi
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamSeriesEpisodeDto
import com.popcorn.live.xtream.XtreamSeriesInfoResponseDto
import com.popcorn.live.xtream.XtreamUrlFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackViewModelTest {
    @Test
    fun nextEpisodeCrossesSeasonsAndDoesNotLoopOrAcceptOldCallbacks() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = playbackViewModel(RecordingUserLibraryStore(), dispatcher)
            val first = SeriesEpisode("one", "Départ", 1, 1, "mp4")
            val next = SeriesEpisode("two", "Retour", 2, 1, "mkv")
            viewModel.selectEpisode(seriesFixture(), first, episodes = listOf(next, first))
            val initial = viewModel.selectedPlayback.value!!
            assertEquals(next, initial.seriesQueue?.nextEpisode)
            viewModel.playNextEpisode(initial.content.key)
            val current = viewModel.selectedPlayback.value!!
            assertEquals("two", current.progressTarget?.itemId)
            assertEquals(0L, current.startPositionMillis)
            assertNull(current.seriesQueue?.nextEpisode)
            viewModel.playNextEpisode(initial.content.key)
            viewModel.playNextEpisode(current.content.key)
            assertEquals(current, viewModel.selectedPlayback.value)
        }
    }

    @Test
    fun lateProgressIsBoundToOriginalEpisodeEvenAfterClosingPlayback() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            val first = SeriesEpisode("one", "Départ", 1, 1, "mp4")
            val next = SeriesEpisode("two", "Retour", 1, 2, "mp4")
            viewModel.selectEpisode(seriesFixture(), first, episodes = listOf(first, next))
            val initial = viewModel.selectedPlayback.value!!
            viewModel.onFirstFrameRendered(initial.content.key)
            viewModel.playNextEpisode(initial.content.key)
            viewModel.recordPlaybackProgress(initial, 90_000L, 2_400_000L)
            viewModel.closePlayback()
            viewModel.recordPlaybackProgress(initial, 95_000L, 2_400_000L, terminal = true)
            advanceUntilIdle()
            val saved = store.progress.value.getValue(LibraryItemKind.Series).single()
            assertEquals("one", saved.itemId)
            assertEquals(95_000L, saved.positionMillis)
        }
    }

    @Test
    fun finishingMarksOriginalEpisodeWatchedWithoutMarkingTheNextOne() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            val first = SeriesEpisode("one", "Départ", 1, 1, "mp4")
            val next = SeriesEpisode("two", "Retour", 1, 2, "mp4")
            viewModel.selectEpisode(seriesFixture(), first, episodes = listOf(first, next))
            val initial = viewModel.selectedPlayback.value!!
            viewModel.onFirstFrameRendered(initial.content.key)
            viewModel.recordPlaybackProgress(initial, 2_400_000L, 2_400_000L)
            viewModel.onPlaybackEnded(initial)
            viewModel.playNextEpisode(initial.content.key)
            viewModel.recordPlaybackProgress(initial, 2_400_000L, 2_400_000L, terminal = true)
            advanceUntilIdle()
            assertEquals(setOf("one"), store.watched.value)
            assertEquals(emptyList<PlaybackProgress>(), store.progress.value[LibraryItemKind.Series])
            assertEquals("two", viewModel.selectedPlayback.value?.progressTarget?.itemId)
        }
    }

    @Test
    fun replayingSameEpisodeCreatesANewPlaybackSession() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = playbackViewModel(RecordingUserLibraryStore(), dispatcher)
            val episode = SeriesEpisode("one", "Départ", 1, 1, "mp4")
            viewModel.selectEpisode(seriesFixture(), episode)
            val initial = viewModel.selectedPlayback.value!!.content.key
            viewModel.closePlayback()
            viewModel.selectEpisode(seriesFixture(), episode)
            assertNotEquals(initial, viewModel.selectedPlayback.value!!.content.key)
        }
    }

    @Test
    fun livePlaybackUsesHlsOnlyUrlAndRecordsLastChannelAfterFirstFrame() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)

            viewModel.selectLiveChannel(channel(streamId = 42, name = "France 24"))
            advanceUntilIdle()

            assertEquals("https://iptv.example.com/live/Mike/1234/42.m3u8", viewModel.selectedPlayback.value?.urls?.url)
            assertNull(store.lastPlayback.value[LibraryItemKind.Live])
            viewModel.onFirstFrameRendered(viewModel.selectedPlayback.value!!.content.key)
            advanceUntilIdle()
            assertEquals("42", store.lastPlayback.value[LibraryItemKind.Live])
        }
    }

    @Test
    fun returningFromCatalogueResumesOriginalChannelWithoutOfferingTheSameProgrammeAgain() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = playbackViewModel(RecordingUserLibraryStore(), dispatcher)
            val channel = channel(streamId = 42, name = "France 24")
            viewModel.selectLiveChannel(channel)
            val initial = viewModel.selectedPlayback.value!!

            assertTrue(viewModel.parkLivePlayback(programmeStartAtMillis = 10_000L))
            viewModel.closePlayback()
            assertTrue(viewModel.restoreLivePlayback())

            val restored = viewModel.selectedPlayback.value!!
            assertEquals(42, restored.liveChannelId)
            assertEquals(initial.urls, restored.urls)
            assertNotEquals(initial.content.key, restored.content.key)
            assertEquals(10_000L, restored.suppressedCatalogueProgrammeStart)

            viewModel.selectLiveChannel(channel)
            assertNull(viewModel.selectedPlayback.value?.suppressedCatalogueProgrammeStart)
            advanceUntilIdle()
        }
    }

    @Test
    fun returningFromSearchResumesOriginalChannelWithItsProgrammeOffer() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = playbackViewModel(RecordingUserLibraryStore(), dispatcher)
            viewModel.selectLiveChannel(channel(streamId = 42, name = "France 24"))
            val initial = viewModel.selectedPlayback.value!!

            assertTrue(viewModel.parkLivePlayback())
            viewModel.closePlayback()
            assertTrue(viewModel.restoreLivePlayback())

            val restored = viewModel.selectedPlayback.value!!
            assertEquals(initial.liveChannel, restored.liveChannel)
            assertEquals(initial.urls, restored.urls)
            assertNull(restored.suppressedCatalogueProgrammeStart)
            assertFalse(viewModel.restoreLivePlayback())
        }
    }

    @Test
    fun switchLiveChannelMovesThroughVisibleChannels() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            val channels = listOf(
                channel(streamId = 1, name = "One"),
                channel(streamId = 2, name = "Two"),
                channel(streamId = 3, name = "Three"),
            )

            viewModel.selectLiveChannel(channels[0])
            val initial = viewModel.selectedPlayback.value!!
            viewModel.onFirstFrameRendered(initial.content.key)
            viewModel.switchLiveChannel(offset = 1, visibleChannels = channels)
            advanceUntilIdle()

            assertEquals(2, viewModel.selectedPlayback.value?.liveChannelId)
            assertEquals("1", store.lastPlayback.value[LibraryItemKind.Live])
            viewModel.onFirstFrameRendered(viewModel.selectedPlayback.value!!.content.key)
            viewModel.onFirstFrameRendered(initial.content.key)
            advanceUntilIdle()
            assertEquals("2", store.lastPlayback.value[LibraryItemKind.Live])
        }
    }

    @Test
    fun retiringDrainsTheFinalPositionAndRejectsLateCallbacksAfterProfileSwitch() = runTest {
        withMainDispatcher { dispatcher ->
            val chloe = RecordingUserLibraryStore()
            val florian = RecordingUserLibraryStore()
            val oldPlayer = playbackViewModel(chloe, dispatcher)
            val episode = SeriesEpisode("same-id", "Départ", 1, 1, "mp4")
            oldPlayer.selectEpisode(seriesFixture(), episode)
            val oldPlayback = oldPlayer.selectedPlayback.value!!
            oldPlayer.onFirstFrameRendered(oldPlayback.content.key)
            oldPlayer.closePlayback()
            oldPlayer.recordPlaybackProgress(oldPlayback, 95_000L, 2_400_000L, terminal = true)
            oldPlayer.retire()
            assertEquals(95_000L, chloe.progress.value.getValue(LibraryItemKind.Series).single().positionMillis)

            val secondPlayer = playbackViewModel(florian, dispatcher)
            secondPlayer.selectEpisode(seriesFixture(), episode)
            secondPlayer.onFirstFrameRendered(secondPlayer.selectedPlayback.value!!.content.key)
            secondPlayer.recordPlaybackProgress(secondPlayer.selectedPlayback.value!!, 150_000L, 2_400_000L)

            val newPlayer = playbackViewModel(chloe, dispatcher)
            newPlayer.selectEpisode(seriesFixture(), episode)
            val newPlayback = newPlayer.selectedPlayback.value!!
            newPlayer.onFirstFrameRendered(newPlayback.content.key)
            newPlayer.recordPlaybackProgress(newPlayback, 160_000L, 2_400_000L)
            oldPlayer.recordPlaybackProgress(oldPlayback, 98_000L, 2_400_000L, terminal = true)
            oldPlayer.onPlaybackEnded(oldPlayback)

            advanceUntilIdle()
            assertEquals(160_000L, chloe.progress.value.getValue(LibraryItemKind.Series).single().positionMillis)
            assertEquals(150_000L, florian.progress.value.getValue(LibraryItemKind.Series).single().positionMillis)
            assertTrue(chloe.watched.value.isEmpty())
        }
    }

    @Test
    fun selectingAnEditionKeepsItsDeclarationAndRejectsAnUnrelatedResume() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = playbackViewModel(RecordingUserLibraryStore(), dispatcher)
            val movie = seriesFixture().copy(id = 42, kind = MediaKind.Movies, name = "|FR| Voyage (2023) FHD MULTI VFF", releaseDate = null)
            val resume = playbackProgress(LibraryItemKind.Movies, "42", movie.name, positionMillis = 2_520_000L)
            viewModel.selectMovie(movie, resume)
            val france = viewModel.selectedPlayback.value!!
            assertEquals("Voyage", france.content.title)
            assertEquals("2023  ·  VFF annoncée", france.content.label)
            assertEquals(2_520_000L, france.startPositionMillis)
            assertEquals("42", france.progressTarget?.itemId)

            viewModel.selectMovie(movie.copy(id = 43, name = "Voyage (2023) VFQ"), resume)
            val quebec = viewModel.selectedPlayback.value!!
            assertEquals("2023  ·  VFQ annoncée", quebec.content.label)
            assertEquals(0L, quebec.startPositionMillis)
            assertEquals("43", quebec.progressTarget?.itemId)
        }
    }

    @Test
    fun movieResumeBuildsPlaybackAndRecordsProgress() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            val progress = playbackProgress(
                kind = LibraryItemKind.Movies,
                itemId = "42",
                title = "Movie One",
                containerExtension = "mkv",
                positionMillis = 90_000L,
            )

            viewModel.selectResume(progress)
            viewModel.onFirstFrameRendered(viewModel.selectedPlayback.value!!.content.key)
            viewModel.recordPlaybackProgress(viewModel.selectedPlayback.value!!, positionMillis = 120_000L, durationMillis = 240_000L)
            advanceUntilIdle()

            assertEquals("https://iptv.example.com/movie/Mike/1234/42.mkv", viewModel.selectedPlayback.value?.urls?.url)
            assertEquals(90_000L, viewModel.selectedPlayback.value?.startPositionMillis)
            assertEquals(120_000L, store.progress.value.getValue(LibraryItemKind.Movies).single().positionMillis)
        }
    }

    @Test
    fun replayingAFinishedMovieKeepsTheNewResumePosition() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            viewModel.selectResume(playbackProgress(LibraryItemKind.Movies, "42", "Film"))
            val movie = viewModel.selectedPlayback.value!!
            viewModel.onFirstFrameRendered(movie.content.key)
            viewModel.recordPlaybackProgress(movie, 900_000L, 900_000L)
            viewModel.onPlaybackEnded(movie)
            viewModel.recordPlaybackProgress(movie, 93_000L, 0L)
            advanceUntilIdle()
            assertEquals(900_000L, store.progress.value.getValue(LibraryItemKind.Movies).single().positionMillis)

            viewModel.onFirstFrameRendered(movie.content.key)
            viewModel.recordPlaybackProgress(movie, 50_000L, 0L)
            advanceUntilIdle()
            assertEquals(50_000L, store.progress.value.getValue(LibraryItemKind.Movies).single().positionMillis)
            viewModel.closePlayback()
            viewModel.recordPlaybackProgress(movie, 75_000L, 0L, terminal = true)
            viewModel.recordPlaybackProgress(movie, 95_000L, 0L, terminal = true)
            advanceUntilIdle()

            assertEquals(75_000L, store.progress.value.getValue(LibraryItemKind.Movies).single().positionMillis)
            assertEquals(0L, store.progress.value.getValue(LibraryItemKind.Movies).single().durationMillis)
            assertTrue(store.watched.value.isEmpty())
        }
    }

    @Test
    fun closingAFinishedMovieDoesNotReinsertAResumePoint() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            viewModel.selectResume(playbackProgress(LibraryItemKind.Movies, "42", "Film"))
            val movie = viewModel.selectedPlayback.value!!
            viewModel.onFirstFrameRendered(movie.content.key)
            viewModel.recordPlaybackProgress(movie, 900_000L, 900_000L)
            viewModel.onPlaybackEnded(movie)
            viewModel.closePlayback()
            viewModel.recordPlaybackProgress(movie, 93_000L, 0L, terminal = true)
            advanceUntilIdle()

            assertEquals(900_000L, store.progress.value.getValue(LibraryItemKind.Movies).single().positionMillis)
        }
    }

    @Test
    fun leavingBeforeTheVideoLoadsKeepsThePreviousResumeIntact() = runTest {
        withMainDispatcher { dispatcher ->
            val progress = playbackProgress(LibraryItemKind.Movies, "42", "Film", positionMillis = 93_000L)
            val store = RecordingUserLibraryStore().apply {
                this.progress.value = mapOf(LibraryItemKind.Movies to listOf(progress))
            }
            val viewModel = playbackViewModel(store, dispatcher)
            viewModel.selectResume(progress)
            val resume = viewModel.selectedPlayback.value!!
            viewModel.recordPlaybackProgress(resume, 93_000L, 0L)
            viewModel.closePlayback()
            viewModel.onFirstFrameRendered(resume.content.key)
            viewModel.recordPlaybackProgress(resume, 93_000L, 0L, terminal = true)
            advanceUntilIdle()
            assertEquals(listOf(progress), store.progress.value[LibraryItemKind.Movies])

            viewModel.selectMovie(seriesFixture().copy(id = 42, kind = MediaKind.Movies, name = "Film"))
            val restart = viewModel.selectedPlayback.value!!
            viewModel.recordPlaybackProgress(restart, 0L, 900_000L)
            viewModel.closePlayback()
            viewModel.recordPlaybackProgress(restart, 0L, 900_000L, terminal = true)
            advanceUntilIdle()

            assertEquals(listOf(progress), store.progress.value[LibraryItemKind.Movies])
        }
    }

    @Test
    fun endingBeforePlaybackStartsRejectsCompletionUntilTheEpisodeActuallyPlays() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            val first = SeriesEpisode("one", "Départ", 1, 1, "mp4")
            val next = SeriesEpisode("two", "Retour", 1, 2, "mp4")
            viewModel.selectEpisode(seriesFixture(), first, episodes = listOf(first, next))
            val episode = viewModel.selectedPlayback.value!!
            viewModel.recordPlaybackProgress(episode, 0L, 0L)
            assertFalse(viewModel.onPlaybackEnded(episode))
            advanceUntilIdle()

            assertTrue(store.watched.value.isEmpty())
            assertTrue(store.progress.value.isEmpty())

            viewModel.onFirstFrameRendered(episode.content.key)
            assertTrue(viewModel.onPlaybackEnded(episode))
            advanceUntilIdle()
            assertEquals(setOf("one"), store.watched.value)
        }
    }

    @Test
    fun replayingAResumedEpisodeWithoutAQueueKeepsItWatchedAndSavesNewProgress() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            viewModel.selectResume(playbackProgress(LibraryItemKind.Series, "one", "Série").copy(parentId = "99"))
            val episode = viewModel.selectedPlayback.value!!
            assertNull(episode.seriesQueue)
            viewModel.onFirstFrameRendered(episode.content.key)
            assertTrue(viewModel.onPlaybackEnded(episode))
            viewModel.recordPlaybackProgress(episode, 55_000L, 180_000L)
            advanceUntilIdle()
            assertEquals(setOf("one"), store.watched.value)
            assertTrue(store.progress.value.getValue(LibraryItemKind.Series).isEmpty())

            viewModel.onFirstFrameRendered(episode.content.key)
            viewModel.closePlayback()
            viewModel.recordPlaybackProgress(episode, 65_000L, 180_000L, terminal = true)
            advanceUntilIdle()
            assertEquals(setOf("one"), store.watched.value)
            val saved = store.progress.value.getValue(LibraryItemKind.Series).single()
            assertEquals("one", saved.itemId)
            assertEquals("99", saved.parentId)
            assertEquals(65_000L, saved.positionMillis)
        }
    }

    @Test
    fun homeChecksOnlyRelevantResumeIdsOnceTheirCatalogueIsKnown() = runTest {
        withMainDispatcher { dispatcher ->
            val movie = playbackProgress(LibraryItemKind.Movies, "42", "Film conservé")
            val missingMovie = playbackProgress(LibraryItemKind.Movies, "404", "Film retiré").copy(updatedAtMillis = 4L)
            val episode = playbackProgress(LibraryItemKind.Series, "ep1", "Série").copy(parentId = "99", updatedAtMillis = 3L)
            val store = RecordingUserLibraryStore().apply {
                progress.value = mapOf(LibraryItemKind.Movies to listOf(missingMovie, movie), LibraryItemKind.Series to listOf(episode))
            }
            val catalogue = RecordingResumeCatalog().apply {
                itemsById[MediaKind.Movies to 42] = seriesFixture().copy(id = 42, kind = MediaKind.Movies)
                movieMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = 10L)
            }
            val viewModel = playbackViewModel(store, dispatcher, MediaCatalogRepository(ResumeSeriesApi(), catalogue))

            assertEquals(listOf(episode, movie), viewModel.homeResumes.first())
            assertEquals(listOf(MediaKind.Movies to 404, MediaKind.Movies to 42), catalogue.requestedItems)

            catalogue.requestedItems.clear()
            catalogue.seriesMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = 20L)
            assertEquals(listOf(movie), viewModel.homeResumes.first())
            assertEquals(listOf(MediaKind.Movies to 404, MediaKind.Series to 99, MediaKind.Movies to 42), catalogue.requestedItems)
        }
    }

    @Test
    fun seriesResumeStartsImmediatelyAndLooksUpOnlyItsSeriesForTheNextEpisode() = runTest {
        withMainDispatcher { dispatcher ->
            val catalogue = RecordingResumeCatalog().apply { itemsById[MediaKind.Series to 99] = seriesFixture() }
            val api = ResumeSeriesApi()
            val viewModel = playbackViewModel(RecordingUserLibraryStore(), dispatcher, MediaCatalogRepository(api, catalogue))
            val progress = playbackProgress(LibraryItemKind.Series, "ep1", "Série").copy(parentId = "99")

            viewModel.selectResume(progress)
            val started = requireNotNull(viewModel.selectedPlayback.value)
            assertEquals(progress.positionMillis, started.startPositionMillis)
            assertNull(started.seriesQueue)

            runCurrent()
            assertEquals(listOf(MediaKind.Series to 99), catalogue.requestedItems)
            assertEquals(listOf(99), api.requestedSeries)
            api.response.complete(XtreamSeriesInfoResponseDto(episodes = mapOf(
                "2" to listOf(XtreamSeriesEpisodeDto(id = JsonPrimitive("ep2"))),
                "1" to listOf(XtreamSeriesEpisodeDto(id = JsonPrimitive("ep1"))),
            )))
            advanceUntilIdle()

            val loaded = requireNotNull(viewModel.selectedPlayback.value)
            assertEquals(started.content.key, loaded.content.key)
            assertEquals("ep2", loaded.seriesQueue?.nextEpisode?.id)

            api.response = CompletableDeferred()
            viewModel.selectResume(progress)
            runCurrent()
            viewModel.selectLiveChannel(channel(7, "Direct"))
            advanceUntilIdle()

            assertEquals(1, api.cancelledRequests)
            assertEquals(7, viewModel.selectedPlayback.value?.liveChannelId)
            assertNull(viewModel.selectedPlayback.value?.seriesQueue)
        }
    }

    @Test
    fun seriesEpisodeSelectionBuildsPlaybackTarget() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)
            val series = MediaItem(
                id = 99,
                kind = MediaKind.Series,
                name = "Show One",
                categoryId = "shows",
                posterUrl = "https://example.com/show.jpg",
                plot = null,
                genre = null,
                rating = null,
                releaseDate = null,
                containerExtension = null,
                sortOrder = 0,
            )
            val episode = SeriesEpisode(
                id = "episode/42",
                title = "Pilot",
                season = 1,
                episodeNumber = 1,
                containerExtension = "mp4",
            )

            viewModel.selectEpisode(series, episode)
            viewModel.onFirstFrameRendered(viewModel.selectedPlayback.value!!.content.key)
            viewModel.recordPlaybackProgress(viewModel.selectedPlayback.value!!, positionMillis = 60_000L, durationMillis = 120_000L)
            advanceUntilIdle()

            assertEquals(
                "https://iptv.example.com/series/Mike/1234/episode%2F42.mp4",
                viewModel.selectedPlayback.value?.urls?.url,
            )
            assertEquals("99", store.progress.value.getValue(LibraryItemKind.Series).single().parentId)
        }
    }

    @Test
    fun invalidMovieResumeClearsPlayback() = runTest {
        withMainDispatcher { dispatcher ->
            val store = RecordingUserLibraryStore()
            val viewModel = playbackViewModel(store, dispatcher)

            viewModel.selectResume(
                playbackProgress(
                    kind = LibraryItemKind.Movies,
                    itemId = "not-an-int",
                    title = "Broken Resume",
                ),
            )

            assertNull(viewModel.selectedPlayback.value)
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

private fun playbackViewModel(
    store: RecordingUserLibraryStore,
    dispatcher: TestDispatcher,
    mediaCatalogRepository: MediaCatalogRepository? = null,
) = PlaybackViewModel(
    xtreamUrlFactory = testUrlFactory,
    userLibraryRepository = UserLibraryRepository(store),
    dispatcher = dispatcher,
    mediaCatalogRepository = mediaCatalogRepository,
)

private val testUrlFactory = XtreamUrlFactory("https://iptv.example.com", "Mike", "1234")

private class RecordingResumeCatalog : MediaCatalogStore {
    val itemsById = mutableMapOf<Pair<MediaKind, Int>, MediaItem>()
    val requestedItems = mutableListOf<Pair<MediaKind, Int>>()
    val movieMetadata = MutableStateFlow(CatalogMetadata())
    val seriesMetadata = MutableStateFlow(CatalogMetadata())

    override fun categories(kind: MediaKind): Flow<List<MediaCategory>> = flowOf(emptyList())
    override fun items(kind: MediaKind): Flow<List<MediaItem>> = error("Resumes should never load the catalog")
    override fun metadata(kind: MediaKind): Flow<CatalogMetadata> = when (kind) {
        MediaKind.Movies -> movieMetadata
        MediaKind.Series -> seriesMetadata
    }

    override suspend fun item(kind: MediaKind, id: Int): MediaItem? {
        val key = kind to id
        requestedItems.add(key)
        return itemsById[key]
    }

    override suspend fun replaceCatalog(
        kind: MediaKind,
        categories: List<MediaCategory>,
        items: List<MediaItem>,
        refreshedAtMillis: Long,
    ) = error("Resumes should never replace the catalog")

    override suspend fun recordRefreshError(kind: MediaKind, message: String) = error("Unexpected refresh")
}

private class ResumeSeriesApi : XtreamApi by OkHttpXtreamApi(testUrlFactory, OkHttpClient()) {
    val requestedSeries = mutableListOf<Int>()
    var response = CompletableDeferred<XtreamSeriesInfoResponseDto>()
    var cancelledRequests = 0

    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto {
        requestedSeries.add(seriesId)
        return try {
            response.await()
        } catch (cancelled: CancellationException) {
            cancelledRequests++
            throw cancelled
        }
    }
}

private fun channel(
    streamId: Int,
    name: String,
) = LiveChannel(
    streamId = streamId,
    name = name,
    categoryId = "news",
    streamIcon = null,
    streamType = "live",
    added = null,
    sortOrder = streamId,
)

private fun playbackProgress(
    kind: LibraryItemKind,
    itemId: String,
    title: String,
    containerExtension: String? = null,
    positionMillis: Long = 30_000L,
) = PlaybackProgress(
    kind = kind,
    itemId = itemId,
    parentId = null,
    title = title,
    imageUrl = null,
    containerExtension = containerExtension,
    positionMillis = positionMillis,
    durationMillis = 180_000L,
    updatedAtMillis = 1L,
)

private class RecordingUserLibraryStore : UserLibraryStore {
    val watched = MutableStateFlow<Set<String>>(emptySet())
    override fun watchedEpisodeIds(): Flow<Set<String>> = watched
    override suspend fun setEpisodeWatched(seriesId: String, episodeId: String, watched: Boolean) {
        this.watched.value = if (watched) this.watched.value + episodeId else this.watched.value - episodeId
        if (watched) progress.value = progress.value + (LibraryItemKind.Series to
            progress.value[LibraryItemKind.Series].orEmpty().filterNot { it.itemId == episodeId })
    }
    val favorites = MutableStateFlow<Map<LibraryItemKind, Set<String>>>(emptyMap())
    val progress = MutableStateFlow<Map<LibraryItemKind, List<PlaybackProgress>>>(emptyMap())
    val lastPlayback = MutableStateFlow<Map<LibraryItemKind, String>>(emptyMap())

    override fun favorites(kind: LibraryItemKind): Flow<Set<String>> =
        favorites.map { current -> current[kind].orEmpty() }

    override fun progress(kind: LibraryItemKind): Flow<List<PlaybackProgress>> =
        progress.map { current -> current[kind].orEmpty() }

    override fun lastPlayback(kind: LibraryItemKind): Flow<String?> =
        lastPlayback.map { current -> current[kind] }

    override suspend fun isFavorite(kind: LibraryItemKind, itemId: String): Boolean =
        favorites.value[kind]?.contains(itemId) == true

    override suspend fun setFavorite(kind: LibraryItemKind, itemId: String, favorite: Boolean) {
        val current = favorites.value
        val nextFavorites = if (favorite) {
            current[kind].orEmpty() + itemId
        } else {
            current[kind].orEmpty() - itemId
        }
        favorites.value = current + (kind to nextFavorites)
    }

    override suspend fun recordProgress(progress: PlaybackProgress) {
        val current = this.progress.value
        val nextProgress = current[progress.kind].orEmpty()
            .filterNot { item -> item.itemId == progress.itemId } + progress
        this.progress.value = current + (progress.kind to nextProgress)
    }

    override suspend fun recordLastPlayback(kind: LibraryItemKind, itemId: String) {
        lastPlayback.value = lastPlayback.value + (kind to itemId)
    }
}

private fun seriesFixture() = MediaItem(
    99, MediaKind.Series, "Une histoire", "shows", null, null, null, null, null, null, 0,
)
