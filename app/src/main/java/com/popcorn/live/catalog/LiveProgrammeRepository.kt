package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamEpgNormalizer
import com.popcorn.live.xtream.XtreamEpgResponseDto
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Session-only, demand-loaded EPG. Programme failures never prevent live playback. */
class LiveProgrammeRepository(
    private val api: XtreamApi,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val cacheTtlMillis: Long = 5 * 60_000L,
    private val errorTtlMillis: Long = 60_000L,
    private val maxCachedChannels: Int = 64,
) {
    private val mutableGuides = MutableStateFlow<Map<Int, LiveProgrammeGuide>>(emptyMap())
    val guides: StateFlow<Map<Int, LiveProgrammeGuide>> = mutableGuides.asStateFlow()

    private val stateMutex = Mutex()
    private val timeZoneMutex = Mutex()
    private val networkSlots = Semaphore(3)
    private val inFlight = mutableMapOf<Int, CompletableDeferred<LiveProgrammeGuide>>()
    private var timeZoneAttempted = false
    private var serverTimeZone: TimeZone? = null

    suspend fun load(streamId: Int, forceRefresh: Boolean = false): LiveProgrammeGuide {
        if (streamId <= 0) return LiveProgrammeGuide(streamId, errorMessage = UNAVAILABLE)
        var owner = false
        var previous: LiveProgrammeGuide? = null
        val request = stateMutex.withLock {
            val cached = mutableGuides.value[streamId]
            if (!forceRefresh && cached != null && isFresh(cached)) return cached
            inFlight[streamId]?.let { return@withLock it }
            owner = true
            previous = cached
            CompletableDeferred<LiveProgrammeGuide>().also { deferred ->
                inFlight[streamId] = deferred
                publish((cached ?: LiveProgrammeGuide(streamId)).copy(isLoading = true))
            }
        }
        if (!owner) return request.await()

        val result = try {
            val programmes = withContext(dispatcher) {
                networkSlots.withPermit { fetchProgrammes(streamId) }
            }
            LiveProgrammeGuide(
                streamId = streamId,
                programmes = programmes,
                refreshedAtMillis = clock(),
            )
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) {
                stateMutex.withLock {
                    inFlight.remove(streamId)
                    if (previous == null) mutableGuides.value = mutableGuides.value - streamId
                    else publish(checkNotNull(previous).copy(isLoading = false))
                    request.completeExceptionally(cancellation)
                }
            }
            throw cancellation
        } catch (_: Exception) {
            (previous ?: LiveProgrammeGuide(streamId)).copy(
                isLoading = false,
                errorMessage = UNAVAILABLE,
                refreshedAtMillis = clock(),
            )
        }
        withContext(NonCancellable) {
            stateMutex.withLock {
                inFlight.remove(streamId)
                publish(result)
                request.complete(result)
            }
        }
        return result
    }

    private fun isFresh(guide: LiveProgrammeGuide): Boolean {
        if (guide.isLoading) return false
        val refreshedAt = guide.refreshedAtMillis ?: return false
        val ttl = if (guide.errorMessage == null) cacheTtlMillis else errorTtlMillis
        return clock() - refreshedAt in 0 until ttl.coerceAtLeast(0)
    }

    private fun publish(guide: LiveProgrammeGuide) {
        val updated = mutableGuides.value - guide.streamId + (guide.streamId to guide)
        // Insertion order acts as a small LRU for refreshed channels, not a full-catalog cache.
        mutableGuides.value = updated.entries.toList()
            .takeLast(maxCachedChannels.coerceAtLeast(1))
            .associate { it.key to it.value }
    }

    private suspend fun fetchProgrammes(streamId: Int): List<LiveProgramme> {
        var fullFailed = false
        val full = try {
            normalize(api.epg(streamId))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            fullFailed = true
            emptyList()
        }
        val now = clock()
        if (full.any { it.startAtMillis <= now && now < it.endAtMillis }) return full
        return try {
            val short = normalize(api.shortEpg(streamId))
            (short + full).distinctBy { it.startAtMillis }.sortedBy { it.startAtMillis }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            if (fullFailed) throw exception
            // Keep the full schedule even when it has no current listing.
            full
        }
    }

    private suspend fun normalize(response: XtreamEpgResponseDto): List<LiveProgramme> {
        val timeZone = if (XtreamEpgNormalizer.needsServerTimeZone(response)) loadServerTimeZone() else null
        return XtreamEpgNormalizer.programmes(response, timeZone)
    }

    private suspend fun loadServerTimeZone(): TimeZone? = timeZoneMutex.withLock {
        if (!timeZoneAttempted) {
            serverTimeZone = try {
                XtreamEpgNormalizer.serverTimeZone(api.account().serverInfo?.timezone)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                null
            }
            timeZoneAttempted = true
        }
        serverTimeZone
    }

    private companion object {
        const val UNAVAILABLE = "Programme momentanément indisponible"
    }
}
