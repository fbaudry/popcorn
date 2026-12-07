package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamAccountResponseDto
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamEpgResponseDto
import com.popcorn.live.xtream.XtreamLiveCategoryDto
import com.popcorn.live.xtream.XtreamLiveStreamDto
import com.popcorn.live.xtream.XtreamMediaCategoryDto
import com.popcorn.live.xtream.XtreamSeriesDto
import com.popcorn.live.xtream.XtreamSeriesInfoResponseDto
import com.popcorn.live.xtream.XtreamServerInfoDto
import com.popcorn.live.xtream.XtreamVodInfoResponseDto
import com.popcorn.live.xtream.XtreamVodStreamDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveProgrammeRepositoryTest {
    @Test
    fun successfulScheduleIsReusedUntilExpiryAndCanBeRefreshedExplicitly() = runTest {
        val api = EpgApi()
        var now = 10_000L
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler), { now }, cacheTtlMillis = 1_000)

        repository.load(42)
        repository.load(42)
        assertEquals(listOf(42), api.fullCalls)
        assertEquals("Programme", repository.guides.value[42]?.programmes?.single()?.title)
        assertEquals(0, api.accountCalls)

        now += 1_000
        repository.load(42)
        repository.load(42, forceRefresh = true)
        assertEquals(listOf(42, 42, 42), api.fullCalls)
    }

    @Test
    fun unsupportedFullEndpointFallsBackToShortEpgWithoutSurfacingAnError() = runTest {
        val api = EpgApi().apply { full = { error("Unsupported") } }
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler))

        val guide = repository.load(42)

        assertEquals(1, guide.programmes.size)
        assertNull(guide.errorMessage)
        assertEquals(listOf(42), api.shortCalls)
    }

    @Test
    fun fillsTheCurrentProgrammeFromShortEpgWhenFullScheduleOnlyHasFutureListings() = runTest {
        val api = EpgApi().apply {
            full = {
                Json.decodeFromString<XtreamEpgResponseDto>(
                    """{"epg_listings":[{"id":"next","title":"À suivre","start_timestamp":1792440000,"stop_timestamp":1792443600}]}""",
                )
            }
        }
        val now = 1_792_437_000_000L
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler), { now })

        val guide = repository.load(42)

        assertEquals(listOf(42), api.shortCalls)
        assertEquals("Programme", guide.now(now)?.title)
        assertEquals("À suivre", guide.next(now)?.title)

        api.short = { error("Short EPG unavailable") }
        val fullOnly = repository.load(42, forceRefresh = true)
        assertEquals("À suivre", fullOnly.next(now)?.title)
        assertNull(fullOnly.errorMessage)
    }

    @Test
    fun failedRefreshPreservesScheduleAndDoesNotExposeTheProviderException() = runTest {
        val api = EpgApi()
        var now = 10_000L
        val repository = LiveProgrammeRepository(
            api,
            StandardTestDispatcher(testScheduler),
            { now },
            cacheTtlMillis = 1_000,
            errorTtlMillis = 100,
        )
        val original = repository.load(42)
        api.full = { error("Sensitive provider connection details") }
        api.short = { error("Sensitive provider connection details") }

        val failed = repository.load(42, forceRefresh = true)
        assertEquals(original.programmes, failed.programmes)
        assertEquals("Programme momentanément indisponible", failed.errorMessage)
        assertFalse(failed.isLoading)
        repository.load(42)
        assertEquals(2, api.fullCalls.size)

        now += 100
        api.full = { epg() }
        val recovered = repository.load(42)
        assertNull(recovered.errorMessage)
        assertEquals(3, api.fullCalls.size)
    }

    @Test
    fun absentGuideIsCachedAndDoesNotBlockAChannelWithoutEpg() = runTest {
        val api = EpgApi().apply {
            full = { XtreamEpgResponseDto() }
            short = { XtreamEpgResponseDto() }
        }
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler))

        val guide = repository.load(42)
        repository.load(42)

        assertTrue(guide.programmes.isEmpty())
        assertNull(guide.errorMessage)
        assertFalse(guide.isLoading)
        assertEquals(listOf(42), api.fullCalls)
        assertEquals(listOf(42), api.shortCalls)
    }

    @Test
    fun simultaneousLoadsOfOneChannelShareARequestAndPublishLoading() = runTest {
        val api = EpgApi().apply {
            full = {
                delay(100)
                epg()
            }
        }
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler))

        val first = async { repository.load(42) }
        val second = async { repository.load(42) }
        runCurrent()
        assertTrue(repository.guides.value.getValue(42).isLoading)
        advanceUntilIdle()

        assertEquals(first.await(), second.await())
        assertEquals(listOf(42), api.fullCalls)
        assertFalse(repository.guides.value.getValue(42).isLoading)
    }

    @Test
    fun cancellingRequestOwnerClearsLoadingAndAllowsTheNextRequest() = runTest {
        val api = EpgApi().apply { full = { awaitCancellation() } }
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler))
        val request = launch { repository.load(42) }
        runCurrent()
        assertTrue(repository.guides.value.getValue(42).isLoading)

        request.cancelAndJoin()
        assertNull(repository.guides.value[42])
        api.full = { epg() }
        assertEquals(1, repository.load(42).programmes.size)
        assertEquals(2, api.fullCalls.size)
    }

    @Test
    fun cancellingAWaitingConsumerLeavesTheSharedRequestIntact() = runTest {
        val api = EpgApi().apply { full = { delay(100); epg() } }
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler))
        val owner = async { repository.load(42) }
        runCurrent()
        val waiter = launch { repository.load(42) }
        runCurrent()

        waiter.cancelAndJoin()
        advanceUntilIdle()

        assertEquals(1, owner.await().programmes.size)
        assertEquals(1, api.fullCalls.size)
    }

    @Test
    fun browsingSeveralChannelsNeverStartsMoreThanThreeNetworkRequestsTogether() = runTest {
        var active = 0
        var maximum = 0
        val api = EpgApi().apply {
            full = {
                active++
                maximum = maxOf(maximum, active)
                delay(100)
                active--
                epg()
            }
        }
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler))
        val requests = (1..8).map { streamId -> async { repository.load(streamId) } }
        runCurrent()

        assertEquals(3, active)
        advanceUntilIdle()

        assertEquals(3, maximum)
        assertEquals(8, requests.count { it.await().programmes.isNotEmpty() })
    }

    @Test
    fun cacheRemainsBoundedAndInvalidChannelDoesNotTriggerNetwork() = runTest {
        val api = EpgApi()
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler), maxCachedChannels = 2)

        repository.load(1)
        repository.load(2)
        repository.load(3)
        val invalid = repository.load(0)

        assertEquals(setOf(2, 3), repository.guides.value.keys)
        assertEquals(listOf(1, 2, 3), api.fullCalls)
        assertNotNull(invalid.errorMessage)
    }

    @Test
    fun localDatesUseOneSessionServerTimezoneLookupForAllChannels() = runTest {
        val api = EpgApi().apply {
            full = {
                Json.decodeFromString<XtreamEpgResponseDto>(
                    """{"epg_listings":[{"title":"Programme","start":"2026-10-19 21:00:00","end":"2026-10-19 22:00:00"}]}""",
                )
            }
        }
        val repository = LiveProgrammeRepository(api, StandardTestDispatcher(testScheduler))

        val first = repository.load(1)
        val second = repository.load(2)

        assertEquals(1, first.programmes.size)
        assertEquals(first.programmes, second.programmes)
        assertEquals(1, api.accountCalls)
    }
}

private fun epg() = Json.decodeFromString<XtreamEpgResponseDto>(
    """{"epg_listings":[{"id":"first","title":"Programme","start_timestamp":1792436400,"stop_timestamp":1792440000}]}""",
)

private class EpgApi : XtreamApi {
    var full: suspend (Int) -> XtreamEpgResponseDto = { epg() }
    var short: suspend (Int) -> XtreamEpgResponseDto = { epg() }
    val fullCalls = mutableListOf<Int>()
    val shortCalls = mutableListOf<Int>()
    var accountCalls = 0

    override suspend fun epg(streamId: Int): XtreamEpgResponseDto {
        fullCalls += streamId
        return full(streamId)
    }

    override suspend fun shortEpg(streamId: Int, limit: Int): XtreamEpgResponseDto {
        shortCalls += streamId
        return short(streamId)
    }

    override suspend fun account(): XtreamAccountResponseDto {
        accountCalls++
        return XtreamAccountResponseDto(serverInfo = XtreamServerInfoDto(timezone = "Europe/Paris"))
    }

    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> = emptyList()
    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> = emptyList()
    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = emptyList()
    override suspend fun vodInfo(vodId: Int) = XtreamVodInfoResponseDto()
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = emptyList()
    override suspend fun seriesInfo(seriesId: Int) = XtreamSeriesInfoResponseDto()
}
