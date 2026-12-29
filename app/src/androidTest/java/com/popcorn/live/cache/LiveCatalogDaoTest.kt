package com.popcorn.live.cache

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiveCatalogDaoTest {
    @Test
    fun interruptedClassificationRollsBackBeforeRetry() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PopcornDatabase::class.java,
        ).build()
        try {
            val dao = db.liveCatalogDao()
            val channel = LiveChannelEntity(3, "TF1", "fr", null, "live", null, 0, 100)
            val metadata = CatalogMetadataEntity("catalog", 100, null)
            dao.replaceCatalog(listOf(LiveCategoryEntity("fr", "FR| France", 0, 100)), listOf(channel), metadata)
            val store = RoomLiveCatalogStore(db)
            db.openHelper.writableDatabase.execSQL(
                """CREATE TRIGGER stop_classification BEFORE UPDATE OF classificationVersion ON catalog_metadata
                    BEGIN SELECT RAISE(ABORT, 'interrupted'); END""",
            )
            assertTrue(runCatching { store.prepareClassification() }.isFailure)
            assertEquals(channel, dao.observeChannels().first().single())
            assertEquals(metadata, dao.currentMetadata())
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER stop_classification")
            store.prepareClassification()
            assertEquals(channel.copy(popcornCategory = "Généralistes", popcornLanguage = "fra"), dao.observeChannels().first().single())
            assertEquals(metadata.copy(classificationVersion = 2), dao.currentMetadata())
        } finally {
            db.close()
        }
    }

    @Test
    fun replaceCatalogReplacesRowsAndStoresMetadata() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PopcornDatabase::class.java,
        ).build()

        try {
            val dao = db.liveCatalogDao()

            dao.replaceCatalog(
                categories = listOf(LiveCategoryEntity("old", "Old", 0, 100L)),
                channels = listOf(
                    LiveChannelEntity(
                        streamId = 1,
                        name = "Old Channel",
                        categoryId = "old",
                        streamIcon = null,
                        streamType = "live",
                        added = null,
                        sortOrder = 0,
                        lastUpdatedAtMillis = 100L,
                    ),
                ),
                metadata = CatalogMetadataEntity(
                    lastSuccessfulRefreshAt = 100L,
                    lastRefreshError = "old error",
                ),
            )

            dao.replaceCatalog(
                categories = listOf(LiveCategoryEntity("10", "News", 0, 200L)),
                channels = listOf(
                    LiveChannelEntity(
                        streamId = 36475,
                        name = "France 24",
                        categoryId = "10",
                        streamIcon = null,
                        streamType = "live",
                        added = null,
                        sortOrder = 0,
                        lastUpdatedAtMillis = 200L,
                    ),
                ),
                metadata = CatalogMetadataEntity(
                    lastSuccessfulRefreshAt = 200L,
                    lastRefreshError = null,
                ),
            )

            assertEquals(listOf("News"), dao.observeCategories().first().map { row -> row.name })
            assertEquals(listOf("France 24"), dao.observeChannels().first().map { row -> row.name })
            assertEquals(200L, dao.observeMetadata().first()?.lastSuccessfulRefreshAt)
            assertEquals(null, dao.observeMetadata().first()?.lastRefreshError)
        } finally {
            db.close()
        }
    }
}
