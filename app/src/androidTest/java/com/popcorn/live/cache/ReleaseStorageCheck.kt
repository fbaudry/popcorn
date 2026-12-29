package com.popcorn.live.cache

import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseStorageCheck {
    @Test
    fun fullDatabaseRollsBackClassificationAndAllowsTheSameCacheToRetry() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), PopcornDatabase::class.java).build()
        try {
            val dao = db.liveCatalogDao()
            val source = LiveChannelEntity(3, "TF1", "fr", null, "live", null, 0, 100)
            val group = LiveCategoryEntity("fr", "FR| France", 0, 100)
            val stamp = CatalogMetadataEntity("catalog", 100, null)
            dao.replaceCatalog(listOf(group), listOf(source), stamp)
            val sql = db.openHelper.writableDatabase
            val store = RoomLiveCatalogStore(db)
            sql.execSQL("CREATE TABLE pressure(blob BLOB)")
            sql.execSQL("""CREATE TRIGGER quota BEFORE UPDATE OF classificationVersion ON catalog_metadata
                BEGIN INSERT INTO pressure VALUES (zeroblob(8388608)); END""")
            sql.query("PRAGMA max_page_count=64").use { assertTrue(it.moveToFirst()); assertEquals(64, it.getInt(0)) }
            val failure = runCatching { store.prepareClassification() }.exceptionOrNull()
            assertNotNull(failure)
            assertTrue(failure.toString(), generateSequence(failure) { it.cause }.any { it is SQLiteFullException })
            assertEquals(stamp, dao.currentMetadata())
            assertEquals(listOf(source), dao.observeChannels().first())
            assertEquals(listOf(group), dao.observeCategories().first())
            sql.query("PRAGMA max_page_count=8192").use { assertTrue(it.moveToFirst()) }
            sql.execSQL("DROP TRIGGER quota")
            repeat(2) {
                store.prepareClassification()
                assertEquals(stamp.copy(classificationVersion = 2), dao.currentMetadata())
                assertEquals(listOf(source.copy(popcornCategory="Généralistes", popcornLanguage="fra")), dao.observeChannels().first())
            }
        } finally {
            db.close()
        }
    }
}
