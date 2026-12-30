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

    suspend fun hasItems(kind: MediaKind): Boolean = items(kind).first().isNotEmpty()

    suspend fun cachedMoviePreview(limit: Int): List<MediaItem> =
        items(MediaKind.Movies).first().take(limit)

    suspend fun cachedSeriesPreview(limit: Int): List<MediaItem> = emptyList()

    // A missing index falls back to the ordinary preview. The selector only sees lightweight rows.
    suspend fun sampledCards(
        kind: MediaKind,
        language: String?,
        select: (List<MediaItem>, Map<String, List<String>>) -> List<Int>,
    ): List<MediaItem>? = null

    fun categoryRevision(kind: MediaKind): Flow<Long> =
        metadata(kind).map { it.lastSuccessfulRefreshAt ?: 0L }.distinctUntilChanged()

    suspend fun categoryPreview(kind: MediaKind, categoryId: String, limit: Int): List<MediaItem> = emptyList()

    suspend fun categorySamples(kind: MediaKind, categoryIds: List<String>): Map<String, List<MediaItem>> = emptyMap()

    suspend fun item(kind: MediaKind, id: Int): MediaItem? =
        items(kind).first().firstOrNull { it.id == id }

    suspend fun scanTitles(kind: MediaKind, consume: (MediaItem) -> Unit) {
        items(kind).first().forEach(consume)
    }

    suspend fun prepareProgrammeTitles(kind: MediaKind) = Unit

    // Null denotes an unprepared index. An empty result is a definitive miss.
    suspend fun programmeCandidates(kind: MediaKind, title: String): List<MediaItem>? = null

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
    internal val moviePages = store as? MoviePages
    internal val seriesPages = store as? SeriesPages
    private val writeErrors = MediaKind.entries.associateWith { MutableStateFlow<String?>(null) }
    private val refreshMutexes = MediaKind.entries.associateWith { Mutex() }
    private val completedRefreshes = MediaKind.entries.associateWith { MutableStateFlow(0) }

    fun categories(kind: MediaKind): Flow<List<MediaCategory>> = store.categories(kind).map { entries ->
        // A missing label is displayable. A missing key cannot identify a filter or a cursor.
        entries.filter { it.id.isNotBlank() }.distinctBy { it.id }
    }

    internal fun categoryRevision(kind: MediaKind): Flow<Long> = store.categoryRevision(kind)

    internal suspend fun categoryPreview(kind: MediaKind, categoryId: String, limit: Int = 8): List<MediaItem> =
        if (limit <= 0) emptyList() else readPreviewOr(emptyList()) {
            store.categoryPreview(kind, categoryId, limit.coerceAtMost(8))
        }

    internal suspend fun categorySamples(kind: MediaKind, categoryIds: List<String>): Map<String, List<MediaItem>> =
        if (categoryIds.isEmpty()) emptyMap() else readPreviewOr(emptyMap()) {
            store.categorySamples(kind, categoryIds.asSequence().distinct().take(64).toList())
        }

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

    fun metadata(kind: MediaKind): Flow<CatalogMetadata> =
        combine(store.metadata(kind), writeErrors.getValue(kind)) { metadata, error ->
            if (error == null) metadata else metadata.copy(lastRefreshError = error)
        }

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
            matcher.search(store, MediaKind.Movies)
            if (matcher.match == null) matcher.search(store, MediaKind.Series)
            matcher.match?.let { candidate ->
                store.item(candidate.kind, candidate.id)?.takeIf(matcher::matches)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    internal suspend fun hasCatalog(kind: MediaKind): Boolean =
        metadata(kind).first().lastSuccessfulRefreshAt != null &&
            (store.hasItems(kind) || store.categories(kind).first().isEmpty())

    internal suspend fun prepareSearch() {
        for (kind in MediaKind.entries) {
            refreshMutexes.getValue(kind).withLock {
                if (kind == MediaKind.Movies) moviePages?.prepareMovies()
                store.prepareProgrammeTitles(kind)
            }
        }
    }

    internal suspend fun cachedPreview(kind: MediaKind, limit: Int): List<MediaItem> = readPreviewOr(emptyList()) {
        when (kind) {
            MediaKind.Movies -> store.cachedMoviePreview(limit)
            MediaKind.Series -> store.cachedSeriesPreview(limit)
        }
    }

    internal suspend fun sampledCards(
        kind: MediaKind,
        language: String?,
        select: (List<MediaItem>, Map<String, List<String>>) -> List<Int>,
    ): List<MediaItem>? = readPreviewOr(null) { store.sampledCards(kind, language, select) }

    private suspend inline fun <T> readPreviewOr(fallback: T, read: () -> T): T = try {
        read()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        fallback
    }

    suspend fun movieDetails(movie: MediaItem): MovieDetails {
        require(movie.kind == MediaKind.Movies) {
            "Movie details can only be loaded for movie media items."
        }
        return XtreamMovieNormalizer.details(api.vodInfo(movie.id), movie)
    }

    suspend fun refresh(kind: MediaKind, force: Boolean = true): RefreshResult = refreshMutexes.getValue(kind).withLock {
        val writeError = writeErrors.getValue(kind)
        if (kind == MediaKind.Movies && moviePages != null) {
            try {
                moviePages.prepareMovies()
                writeError.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A migrated cache is still readable with the original title reader.
                writeError.value = "Préparation du catalogue indisponible"
            }
        }
        val result = try {
            if (!force) {
                val metadata = metadata(kind).first()
                val now = clock()
                val recentRefresh = when (kind) {
                    MediaKind.Movies -> metadata.lastSuccessfulRefreshAt?.takeIf {
                        metadata.lastRefreshError == null && now - it in 0L..MOVIE_CATALOG_MAX_AGE_MILLIS
                    }
                    MediaKind.Series -> recentCatalogRefresh(metadata, now, SERIES_CATALOG_MAX_AGE_MILLIS)
                }
                // Older versions could timestamp a list with categories but no titles as fresh.
                if (recentRefresh != null && (store.hasItems(kind) || store.categories(kind).first().isEmpty())) {
                    return@withLock RefreshResult.Success(recentRefresh)
                }
            }
            val categories = when (kind) {
                MediaKind.Movies -> XtreamNormalizer.mediaCategories(api.vodCategories(), kind)
                MediaKind.Series -> XtreamNormalizer.mediaCategories(api.seriesCategories(), kind)
            }
            val items = when (kind) {
                MediaKind.Movies -> XtreamNormalizer.movies(api.vodStreams())
                MediaKind.Series -> XtreamNormalizer.series(api.series())
            }
            check(items.isNotEmpty() || categories.isEmpty()) { "Catalogue reçu sans titres" }
            val refreshedAtMillis = clock()

            store.replaceCatalog(
                kind = kind,
                categories = categories,
                items = items,
                refreshedAtMillis = refreshedAtMillis,
            )

            writeError.value = null
            RefreshResult.Success(refreshedAtMillis)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val message = throwable.message
                ?.takeIf(String::isNotBlank)
                ?: "Xtream media refresh failed"

            try {
                store.recordRefreshError(kind, message)
                writeError.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                writeError.value = message
            }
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
