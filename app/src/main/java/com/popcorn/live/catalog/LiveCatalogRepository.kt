package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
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

    suspend fun hasChannels(): Boolean = channels.first().isNotEmpty()
    suspend fun prepareClassification() = Unit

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
    private val writeError = MutableStateFlow<String?>(null)
    val metadata: Flow<CatalogMetadata> = combine(store.metadata, writeError) { metadata, error ->
        if (error == null) metadata else metadata.copy(lastRefreshError = error)
    }

    internal suspend fun hasCatalog(): Boolean =
        metadata.first().lastSuccessfulRefreshAt != null &&
            (store.hasChannels() || categories.first().isEmpty())

    suspend fun refresh(force: Boolean = true): RefreshResult = refreshMutex.withLock {
        try {
            if (!force) {
                store.prepareClassification()
                recentCatalogRefresh(metadata.first(), clock(), LIVE_CATALOG_MAX_AGE_MILLIS)?.let {
                    return@withLock RefreshResult.Success(it)
                }
            }
            val liveCategories = api.liveCategories()
            val categories = XtreamNormalizer.categories(liveCategories)
            val streams = api.liveStreams()
            val channels = XtreamNormalizer.channels(
                input = streams,
                categories = liveCategories,
            )
            check(channels.isNotEmpty() || categories.isEmpty()) { "Catalogue reçu sans chaînes" }
            val refreshedAtMillis = clock()

            store.replaceCatalog(
                categories = categories,
                channels = LiveChannelClassifier.classify(categories, channels, streams),
                refreshedAtMillis = refreshedAtMillis,
            )

            writeError.value = null
            RefreshResult.Success(refreshedAtMillis)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val message = throwable.message
                ?.takeIf(String::isNotBlank)
                ?: "Xtream refresh failed"

            try {
                store.recordRefreshError(message)
                writeError.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A full disk can also prevent updating the error column.
                writeError.value = message
            }
            RefreshResult.Failure(message)
        }
    }
}

private const val LIVE_CATALOG_MAX_AGE_MILLIS = 60 * 60 * 1000L

internal fun recentCatalogRefresh(metadata: CatalogMetadata, now: Long, maxAgeMillis: Long): Long? =
    metadata.lastSuccessfulRefreshAt?.takeIf {
        metadata.lastRefreshError == null && now - it in 0 until maxAgeMillis
    }
