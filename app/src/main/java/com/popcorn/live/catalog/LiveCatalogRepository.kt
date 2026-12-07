package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CatalogMetadata(
    val lastSuccessfulRefreshAt: Long? = null,
    val lastRefreshError: String? = null,
)

sealed interface RefreshResult {
    data class Success(val refreshedAtMillis: Long) : RefreshResult
    data class Failure(val message: String) : RefreshResult
}

interface LiveCatalogStore {
    val categories: Flow<List<LiveCategory>>
    val channels: Flow<List<LiveChannel>>
    val metadata: Flow<CatalogMetadata>

    suspend fun replaceCatalog(
        categories: List<LiveCategory>,
        channels: List<LiveChannel>,
        refreshedAtMillis: Long,
    )

    suspend fun recordRefreshError(message: String)
}

class LiveCatalogRepository(
    private val api: XtreamApi,
    private val store: LiveCatalogStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val refreshMutex = Mutex()

    val categories: Flow<List<LiveCategory>> = store.categories
    val channels: Flow<List<LiveChannel>> = store.channels
    val metadata: Flow<CatalogMetadata> = store.metadata

    suspend fun refresh(force: Boolean = true): RefreshResult = refreshMutex.withLock {
        if (!force) {
            recentCatalogRefresh(metadata.first(), clock(), LIVE_CATALOG_MAX_AGE_MILLIS)?.let {
                return@withLock RefreshResult.Success(it)
            }
        }
        try {
            val liveCategories = api.liveCategories()
            val categories = XtreamNormalizer.categories(liveCategories)
            val channels = XtreamNormalizer.channels(
                input = api.liveStreams(),
                categories = liveCategories,
            )
            val refreshedAtMillis = clock()

            store.replaceCatalog(
                categories = categories,
                channels = channels,
                refreshedAtMillis = refreshedAtMillis,
            )

            RefreshResult.Success(refreshedAtMillis)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val message = throwable.message
                ?.takeIf(String::isNotBlank)
                ?: "Xtream refresh failed"

            store.recordRefreshError(message)
            RefreshResult.Failure(message)
        }
    }
}

private const val LIVE_CATALOG_MAX_AGE_MILLIS = 60 * 60 * 1000L

internal fun recentCatalogRefresh(metadata: CatalogMetadata, now: Long, maxAgeMillis: Long): Long? =
    metadata.lastSuccessfulRefreshAt?.takeIf {
        metadata.lastRefreshError == null && now - it in 0 until maxAgeMillis
    }
