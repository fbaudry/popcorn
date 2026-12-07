package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamNormalizer
import com.popcorn.live.xtream.XtreamMovieNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface MediaCatalogStore {
    fun categories(kind: MediaKind): Flow<List<MediaCategory>>
    fun items(kind: MediaKind): Flow<List<MediaItem>>
    fun metadata(kind: MediaKind): Flow<CatalogMetadata>

    suspend fun cachedMoviePreview(limit: Int): List<MediaItem> =
        items(MediaKind.Movies).first().take(limit)

    suspend fun item(kind: MediaKind, id: Int): MediaItem? =
        items(kind).first().firstOrNull { it.id == id }

    suspend fun scanTitles(kind: MediaKind, consume: (MediaItem) -> Unit) {
        items(kind).first().forEach(consume)
    }

    suspend fun replaceCatalog(
        kind: MediaKind,
        categories: List<MediaCategory>,
        items: List<MediaItem>,
        refreshedAtMillis: Long,
    )

    suspend fun recordRefreshError(kind: MediaKind, message: String)
}

class MediaCatalogRepository(
    private val api: XtreamApi,
    private val store: MediaCatalogStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val refreshMutexes = MediaKind.entries.associateWith { Mutex() }
    private val completedRefreshes = MediaKind.entries.associateWith { MutableStateFlow(0) }

    fun categories(kind: MediaKind): Flow<List<MediaCategory>> = store.categories(kind)

    internal fun observeItems(kind: MediaKind): Flow<MediaCatalogRead> = flow {
        val refreshes = completedRefreshes.getValue(kind)
        var lastItems = emptyList<MediaItem>()
        while (true) {
            val lastRefresh = refreshes.value
            var readFailed = false
            flow { emitAll(store.items(kind)) }
                .map { items ->
                    lastItems = items
                    MediaCatalogRead(items)
                }
                .catch { failure ->
                    if (failure !is Exception || failure is CancellationException) throw failure
                    readFailed = true
                    emit(MediaCatalogRead(lastItems, failed = true))
                }
                .collect { emit(it) }
            if (!readFailed) return@flow
            refreshes.first { it != lastRefresh }
        }
    }

    fun metadata(kind: MediaKind): Flow<CatalogMetadata> = store.metadata(kind)

    suspend fun item(kind: MediaKind, id: Int): MediaItem? = store.item(kind, id)

    internal suspend fun itemIfReadable(kind: MediaKind, id: Int): MediaItem? = try {
        item(kind, id)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun programmeMatch(title: String): Flow<MediaItem?> = combine(
        metadata(MediaKind.Movies).map { it.lastSuccessfulRefreshAt }.distinctUntilChanged(),
        metadata(MediaKind.Series).map { it.lastSuccessfulRefreshAt }.distinctUntilChanged(),
        ::Pair,
    ).mapLatest {
        val matcher = ProgrammeMediaMatcher(title)
        if (!matcher.hasTitle) return@mapLatest null
        try {
            store.scanTitles(MediaKind.Movies, matcher::consider)
            if (matcher.match == null) store.scanTitles(MediaKind.Series, matcher::consider)
            matcher.match?.let { candidate ->
                store.item(candidate.kind, candidate.id)?.takeIf(matcher::matches)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    suspend fun cachedMoviePreview(limit: Int): List<MediaItem> = try {
        store.cachedMoviePreview(limit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun movieDetails(movie: MediaItem): MovieDetails {
        require(movie.kind == MediaKind.Movies) {
            "Movie details can only be loaded for movie media items."
        }
        return XtreamMovieNormalizer.details(api.vodInfo(movie.id), movie)
    }

    suspend fun refresh(kind: MediaKind, force: Boolean = true): RefreshResult = refreshMutexes.getValue(kind).withLock {
        if (!force) {
            val metadata = metadata(kind).first()
            val now = clock()
            val recentRefresh = when (kind) {
                MediaKind.Movies -> metadata.lastSuccessfulRefreshAt?.takeIf {
                    now - it in 0L..MOVIE_CATALOG_MAX_AGE_MILLIS
                }
                MediaKind.Series -> recentCatalogRefresh(metadata, now, SERIES_CATALOG_MAX_AGE_MILLIS)
            }
            if (recentRefresh != null) return@withLock RefreshResult.Success(recentRefresh)
        }
        val result = try {
            val categories = when (kind) {
                MediaKind.Movies -> XtreamNormalizer.mediaCategories(api.vodCategories(), kind)
                MediaKind.Series -> XtreamNormalizer.mediaCategories(api.seriesCategories(), kind)
            }
            val items = when (kind) {
                MediaKind.Movies -> XtreamNormalizer.movies(api.vodStreams())
                MediaKind.Series -> XtreamNormalizer.series(api.series())
            }
            val refreshedAtMillis = clock()

            store.replaceCatalog(
                kind = kind,
                categories = categories,
                items = items,
                refreshedAtMillis = refreshedAtMillis,
            )

            RefreshResult.Success(refreshedAtMillis)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val message = throwable.message
                ?.takeIf(String::isNotBlank)
                ?: "Xtream media refresh failed"

            store.recordRefreshError(kind, message)
            RefreshResult.Failure(message)
        }
        completedRefreshes.getValue(kind).update { it + 1 }
        result
    }

    suspend fun seriesDetails(series: MediaItem): SeriesDetails {
        require(series.kind == MediaKind.Series) {
            "Series details can only be loaded for series media items."
        }

        return XtreamNormalizer.seriesDetails(
            response = api.seriesInfo(series.id),
            fallback = series,
        )
    }
}

internal data class MediaCatalogRead(val items: List<MediaItem>, val failed: Boolean = false)

private const val MOVIE_CATALOG_MAX_AGE_MILLIS = 12 * 60 * 60 * 1000L
private const val SERIES_CATALOG_MAX_AGE_MILLIS = 6 * 60 * 60 * 1000L
