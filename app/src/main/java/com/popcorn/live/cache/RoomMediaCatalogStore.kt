package com.popcorn.live.cache

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.MediaCatalogStore
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.mediaCatalogOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update

class RoomMediaCatalogStore(
    private val dao: MediaCatalogDao,
    private val browseDao: MediaBrowseDao,
) : MediaCatalogStore {
    private val sameTimestampReplacements = MediaKind.entries.associateWith { MutableStateFlow(0L) }

    override fun categories(kind: MediaKind): Flow<List<MediaCategory>> =
        dao.observeCategories(kind.storageKey).map { rows -> rows.map(MediaCategoryEntity::toDomain) }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun items(kind: MediaKind): Flow<List<MediaItem>> = combine(
        dao.observeMetadata(kind.storageKey).map { it?.lastSuccessfulRefreshAt }.distinctUntilChanged(),
        sameTimestampReplacements.getValue(kind),
        ::Pair,
    ).mapLatest {
        val items = ArrayList<MediaItem>()
        scanTitles(kind) { items += it }
        items.sortWith(mediaCatalogOrder)
        items
    }

    override suspend fun scanTitles(kind: MediaKind, consume: (MediaItem) -> Unit) =
        browseDao.scanTitles(kind, consume)

    override suspend fun item(kind: MediaKind, id: Int): MediaItem? =
        browseDao.item(kind.storageKey, id)?.toDomain(kind)

    override suspend fun cachedMoviePreview(limit: Int): List<MediaItem> = browseDao
        .firstCards(MediaKind.Movies.storageKey, limit.coerceIn(0, MAX_PREVIEW_COUNT))
        .map { it.toDomain(MediaKind.Movies) }

    override fun metadata(kind: MediaKind): Flow<CatalogMetadata> =
        dao.observeMetadata(kind.storageKey).map { row -> row?.toDomain() ?: CatalogMetadata() }

    override suspend fun replaceCatalog(
        kind: MediaKind,
        categories: List<MediaCategory>,
        items: List<MediaItem>,
        refreshedAtMillis: Long,
    ) {
        val sameTimestamp = dao.currentMetadata(kind.storageKey)?.lastSuccessfulRefreshAt == refreshedAtMillis
        dao.replaceCatalog(
            kind = kind.storageKey,
            categories = categories.map { category -> category.toEntity(refreshedAtMillis) },
            items = items.map { item -> item.toEntity(refreshedAtMillis) },
            metadata = MediaMetadataEntity(
                kind = kind.storageKey,
                lastSuccessfulRefreshAt = refreshedAtMillis,
                lastRefreshError = null,
            ),
        )
        if (sameTimestamp) sameTimestampReplacements.getValue(kind).update { it + 1 }
    }

    override suspend fun recordRefreshError(kind: MediaKind, message: String) {
        val current = dao.currentMetadata(kind.storageKey)

        dao.upsertMetadata(
            MediaMetadataEntity(
                kind = kind.storageKey,
                lastSuccessfulRefreshAt = current?.lastSuccessfulRefreshAt,
                lastRefreshError = message,
            ),
        )
    }

    private companion object {
        const val MAX_PREVIEW_COUNT = 80
    }
}
