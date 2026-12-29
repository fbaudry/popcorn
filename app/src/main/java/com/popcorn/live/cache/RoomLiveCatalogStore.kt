package com.popcorn.live.cache

import androidx.room.withTransaction
import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveCatalogStore
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelClassifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class RoomLiveCatalogStore(
    private val database: PopcornDatabase,
) : LiveCatalogStore {
    private val dao = database.liveCatalogDao()

    override val categories: Flow<List<LiveCategory>> =
        dao.observeCategories().map { rows -> rows.map(LiveCategoryEntity::toDomain) }

    override val channels: Flow<List<LiveChannel>> =
        dao.observeChannels().map { rows -> rows.map(LiveChannelEntity::toDomain) }

    override val metadata: Flow<CatalogMetadata> =
        dao.observeMetadata().map { row -> row?.toDomain() ?: CatalogMetadata() }

    override suspend fun hasChannels(): Boolean =
        database.openHelper.readableDatabase.query("SELECT 1 FROM live_channels LIMIT 1").use { it.moveToFirst() }

    override suspend fun prepareClassification() {
        val current = dao.currentMetadata() ?: return
        if (current.lastSuccessfulRefreshAt == null || current.classificationVersion == LiveChannelClassifier.VERSION) return

        // Old caches have display names but no original prefixes or EPG IDs. The next sync uses both.
        val cached = channels.first()
        val changes = LiveChannelClassifier.classify(categories.first(), cached).mapIndexedNotNull { i, channel ->
            if (channel == cached[i]) null else LiveClassification(
                channel.streamId, channel.popcornCategory, channel.popcornLanguage, channel.sectionHeader,
            )
        }
        database.withTransaction {
            if (dao.currentMetadata() != current) return@withTransaction
            dao.updateClassification(changes)
            dao.upsertMetadata(current.copy(classificationVersion = LiveChannelClassifier.VERSION))
        }
    }

    override suspend fun replaceCatalog(
        categories: List<LiveCategory>,
        channels: List<LiveChannel>,
        refreshedAtMillis: Long,
    ) {
        dao.replaceCatalog(
            categories = categories.map { category -> category.toEntity(refreshedAtMillis) },
            channels = channels.map { channel -> channel.toEntity(refreshedAtMillis) },
            metadata = CatalogMetadataEntity(
                lastSuccessfulRefreshAt = refreshedAtMillis,
                lastRefreshError = null,
                classificationVersion = LiveChannelClassifier.VERSION,
            ),
        )
    }

    override suspend fun recordRefreshError(message: String) {
        val current = dao.currentMetadata() ?: CatalogMetadataEntity(lastSuccessfulRefreshAt = null, lastRefreshError = null)
        dao.upsertMetadata(current.copy(lastRefreshError = message))
    }
}
