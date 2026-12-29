package com.popcorn.live.cache

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MovieScope
import com.popcorn.live.catalog.ProgrammeMediaMatcher
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMigrationBaselineTest {
    @get:Rule
    val liveHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PopcornDatabase::class.java,
    )

    @get:Rule
    val mediaHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PopcornMediaDatabase::class.java,
    )

    @get:Rule
    val userHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PopcornUserDatabase::class.java,
    )

    @Test
    fun populatedLiveVersionOneKeepsBouquetsAndFreshnessAcrossTwoOfflineStarts() = runBlocking {
        liveHelper.createDatabase(LIVE_DATABASE_NAME, 1).use { db ->
            db.execSQL("INSERT INTO catalog_metadata VALUES ('catalog', 110, 'Hors ligne')")
            db.execSQL("INSERT INTO live_categories VALUES ('a', 'FR| France', 0, 100)")
            db.execSQL(
                """INSERT INTO live_channels VALUES
                    (9, 'France 2', 'a', 'logo', 'live', '77', 0, 100),
                    (8, 'Station inconnue', 'a', NULL, 'live', NULL, 1, 100)""",
            )
        }
        repeat(2) {
            val database = Room.databaseBuilder(
                ApplicationProvider.getApplicationContext(),
                PopcornDatabase::class.java,
                LIVE_DATABASE_NAME,
            ).addMigrations(PopcornDatabase.MIGRATION_1_2).build()
            try {
                val dao = database.liveCatalogDao()
                val store = RoomLiveCatalogStore(database)
                if (it == 0) assertEquals(0, dao.currentMetadata()?.classificationVersion)
                else assertEquals("Généralistes", store.channels.first().first().popcornCategory)
                store.prepareClassification()
                assertEquals(CatalogMetadataEntity("catalog", 110, "Hors ligne", 2), dao.currentMetadata())
                assertEquals(LiveCategoryEntity("a", "FR| France", 0, 100), dao.observeCategories().first().single())
                assertEquals(
                    listOf(
                        LiveChannelEntity(9, "France 2", "a", "logo", "live", "77", 0, 100, "Généralistes", "fra"),
                        LiveChannelEntity(8, "Station inconnue", "a", null, "live", null, 1, 100),
                    ),
                    dao.observeChannels().first(),
                )
            } finally {
                database.close()
            }
        }
    }

    @Test
    fun populatedMediaVersionOneKeepsSearchAndBothEditionsAcrossTwoOfflineStarts() = runBlocking {
        mediaHelper.createDatabase(MEDIA_DATABASE_NAME, 1).use { db ->
            db.execSQL("INSERT INTO media_metadata VALUES ('movies', 100, 'Hors ligne'), ('series', 110, NULL)")
            db.execSQL("INSERT INTO media_categories VALUES ('movies', 'a', 'Cinéma', 0, 100)")
            for (id in 1..42) {
                val title = when (id) {
                    41 -> "|FR| Le départ (2023) VFF"
                    42 -> "|FR| Le départ (2023) VFQ"
                    else -> "Film $id"
                }
                db.execSQL(
                    """INSERT INTO media_items (kind,id,name,categoryId,sortOrder,lastUpdatedAtMillis)
                        VALUES ('movies', ?, ?, 'a', ?, 100)""",
                    arrayOf<Any>(id, title, id),
                )
            }
            db.execSQL(
                """INSERT INTO media_items (kind,id,name,categoryId,sortOrder,lastUpdatedAtMillis)
                    VALUES ('series', 41, 'Les roses', 'b', 1, 110)""",
            )
        }
        withMediaDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            assertFalse(store.revisions.first().ready)
            assertEquals("Cinéma", store.categories(MediaKind.Movies).first().single().name)
            assertEquals(listOf(41, 42), store.editions(41).map { it.id })
            assertEquals("Les roses", store.item(MediaKind.Series, 41)?.name)
            store.prepareMovies()
            store.prepareProgrammeTitles(MediaKind.Series)
        }
        withMediaDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            store.prepareMovies()
            store.prepareProgrammeTitles(MediaKind.Series)
            assertEquals(MediaMetadataEntity("movies", 100, "Hors ligne", 1, 1, 1), db.mediaCatalogDao().currentMetadata("movies"))
            assertEquals(MediaMetadataEntity("series", 110, null, 1, 0, 1), db.mediaCatalogDao().currentMetadata("series"))
            val hits = store.open(MovieScope(1, query = "depart")).page(null, 0)
            assertEquals(listOf(41, 42), hits?.items?.map { it.id })
            assertEquals(listOf(41, 42), store.editions(42).map { it.id })
            assertEquals(41, store.programmeCandidates(MediaKind.Series, "les roses")?.single()?.id)
        }
    }

    @Test
    fun mediaVersionTwoKeepsProgrammeMatchesBeforeAndAfterOfflineIndexing() = runBlocking {
        mediaHelper.createDatabase(MEDIA_DATABASE_NAME, 2).use { db ->
            db.execSQL("INSERT INTO media_metadata VALUES ('movies', 100, NULL, 5, 1), ('series', 110, NULL, 0, 0)")
            db.execSQL(
                """INSERT INTO media_items (kind,id,name,categoryId,sortOrder,lastUpdatedAtMillis) VALUES
                    ('movies',1,'|FR| Été (2019) HD','a',2,100),
                    ('movies',2,'Été (2019)','b',1,100),
                    ('series',1,'Été (2024)','c',1,110),
                    ('series',2,'Les roses','c',2,110),
                    ('series',3,'Les roses','d',3,110),
                    ('series',4,'Le retour','c',4,110)""",
            )
            db.execSQL("INSERT INTO movie_index VALUES (2,0,'b','ete 2019',NULL,NULL),(1,1,'a','fr ete 2019 hd',NULL,NULL)")
        }
        migrateMedia()
        withMediaDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            suspend fun match(title: String): Pair<MediaKind, Int>? {
                val matcher = ProgrammeMediaMatcher(title)
                matcher.search(store, MediaKind.Movies)
                if (matcher.match == null) matcher.search(store, MediaKind.Series)
                return matcher.match?.let { it.kind to it.id }
            }
            assertEquals(MediaMetadataEntity("movies", 100, null, 5, 1, 0), db.mediaCatalogDao().currentMetadata("movies"))
            store.prepareMovies()
            assertEquals(listOf(2, 1), store.open(MovieScope(5, query = "été")).page(null, 0)?.items?.map { it.id })
            assertEquals(MediaKind.Movies to 2, match("Ete (2019)"))
            assertEquals(MediaKind.Series to 1, match("Été (2024)"))
            store.prepareProgrammeTitles(MediaKind.Movies)
            store.prepareProgrammeTitles(MediaKind.Series)
            assertEquals(MediaMetadataEntity("movies", 100, null, 5, 1, 1), db.mediaCatalogDao().currentMetadata("movies"))
            assertEquals(MediaKind.Movies to 2, match("Ete (2019)"))
            assertEquals(MediaKind.Series to 1, match("Été (2024)"))
            assertEquals(MediaKind.Series to 4, match("Le retour (1999)"))
            assertNull(match("Les roses"))
            assertNull(match("Absent"))
            store.replaceCatalog(MediaKind.Movies, emptyList(), emptyList(), 120L)
            assertNull(match("Été (2019)"))
        }
    }

    @Test
    fun mediaVersionThreeReusesReadyIndexesAndIgnoresIncompleteProgrammeTitles() = runBlocking {
        mediaHelper.createDatabase(MEDIA_DATABASE_NAME, 3).use { db ->
            db.execSQL("INSERT INTO media_metadata VALUES ('movies', 100, NULL, 7, 1, 1), ('series', 90, NULL, 0, 0, 0)")
            db.execSQL(
                """INSERT INTO media_items (kind,id,name,categoryId,sortOrder,lastUpdatedAtMillis) VALUES
                    ('movies',42,'Été','a',1,100), ('series',42,'Hiver','a',1,90)""",
            )
            db.execSQL("INSERT INTO movie_index VALUES (42,0,'a','ete',NULL,NULL)")
            db.execSQL("INSERT INTO programme_titles VALUES ('movies','ete',42), ('series','ancien',42)")
        }
        migrateMedia()
        withMediaDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            assertNull(store.programmeCandidates(MediaKind.Series, "ancien"))
            store.prepareMovies()
            store.prepareProgrammeTitles(MediaKind.Movies)
            store.prepareProgrammeTitles(MediaKind.Series)
            assertEquals(MediaMetadataEntity("movies", 100, null, 7, 1, 1), db.mediaCatalogDao().currentMetadata("movies"))
            assertEquals(42, store.programmeCandidates(MediaKind.Movies, "ete")?.single()?.id)
            assertEquals(42, store.programmeCandidates(MediaKind.Series, "hiver")?.single()?.id)
            assertTrue(store.programmeCandidates(MediaKind.Series, "ancien")!!.isEmpty())
        }
    }

    @Test
    fun mediaVersionFourKeepsGenresAndReadyIndexesForOfflineBrowsing() = runBlocking {
        mediaHelper.createDatabase(MEDIA_DATABASE_NAME, 4).use { db ->
            db.execSQL("INSERT INTO media_metadata VALUES ('movies', 100, 'Hors ligne', 8, 1, 1)")
            db.execSQL(
                """INSERT INTO media_items (kind,id,name,categoryId,genre,sortOrder,lastUpdatedAtMillis)
                    VALUES ('movies',42,'Été','a','Comédie',1,100)""",
            )
            db.execSQL("INSERT INTO movie_index VALUES (42,0,'a','ete',NULL,NULL)")
            db.execSQL("INSERT INTO programme_titles VALUES ('movies','ete',42)")
        }
        migrateMedia()
        withMediaDatabase { db ->
            val store = RoomMediaCatalogStore(db)
            assertEquals(MediaMetadataEntity("movies", 100, "Hors ligne", 8, 1, 1), db.mediaCatalogDao().currentMetadata("movies"))
            val genres = mutableMapOf<Int, String?>()
            db.mediaBrowseDao().scanTitles(MediaKind.Movies) { genres[it.id] = it.genre }
            assertEquals(mapOf(42 to "Comédie"), genres)
            assertEquals(42, store.open(MovieScope(8)).page(null, 0)?.items?.single()?.id)
            val candidate = db.mediaBrowseDao().programmeCandidates("movies", "ete").single()
            assertEquals(42, candidate.id)
            assertNull(candidate.genre)
        }
    }

    @Test
    fun mediaVersionFiveIndexesExistingSeriesOfflineWithoutRebuildingMoviesOrGuide() = runBlocking {
        mediaHelper.createDatabase(MEDIA_DATABASE_NAME, 5).use { db ->
            db.execSQL("INSERT INTO media_metadata VALUES ('movies',100,NULL,9,1,1), ('series',80,'Hors ligne',0,0,1)")
            db.execSQL("INSERT INTO media_categories VALUES ('series','s:1','Été',1,80), ('series','s:2','Été',2,80)")
            db.execSQL(
                """INSERT INTO media_items (kind,id,name,categoryId,sortOrder,lastUpdatedAtMillis) VALUES
                    ('movies',42,'Été','s:1',1,100),
                    ('series',42,'Les roses','s:1',2,80),
                    ('series',43,'Alpha','s:1',2,80),
                    ('series',3,'alpha','s:1',2,80),
                    ('series',4,'Été','s:2',1,80)""",
            )
            db.execSQL("INSERT INTO movie_index VALUES (42,0,'s:1','ete',NULL,NULL)")
            db.execSQL("INSERT INTO programme_titles VALUES ('movies','ete',42), ('series','les roses',42)")
        }
        migrateMedia()
        repeat(2) {
            withMediaDatabase { db ->
                val store = RoomMediaCatalogStore(db)
                assertEquals(MediaMetadataEntity("movies", 100, null, 9, 1, 1), db.mediaCatalogDao().currentMetadata("movies"))
                assertEquals(MediaMetadataEntity("series", 80, "Hors ligne", 1, 0, 1), db.mediaCatalogDao().currentMetadata("series"))
                assertEquals(listOf("s:1", "s:2"), store.categories(MediaKind.Series).first().map { it.id })
                assertEquals(42, store.programmeCandidates(MediaKind.Series, "les roses")?.single()?.id)
                assertEquals("Été", store.categoryPreview(MediaKind.Movies, "s:1", 8).single().name)
                assertEquals(listOf(4, 3, 43, 42), store.cachedSeriesPreview(80).map { it.id })
                assertEquals(listOf(3, 43, 42), store.categoryPreview(MediaKind.Series, "s:1", 8).map { it.id })
                assertEquals(3, store.openSeries(1, "s:1", null).total)
            }
        }
    }

    @Test
    fun userLibrarySchemaVersionOnePreservesRowsUnderLegacyOwner() = runBlocking {
        userHelper.createDatabase(USER_DATABASE_V1_NAME, 1).use { database ->
            database.execSQL("INSERT INTO favorites VALUES ('series', '42', 100)")
            database.execSQL("INSERT INTO playback_progress VALUES ('series', 'episode-1', '42', 'Une histoire', NULL, 'mp4', 90000, 2400000, 200)")
            database.execSQL("INSERT INTO last_playback VALUES ('live', '7', 300)")
        }
        migrateUser(USER_DATABASE_V1_NAME)

        withUserDatabase(USER_DATABASE_V1_NAME) { database ->
            val dao = database.userLibraryDao()
            val legacyId = LibraryOwner.Legacy.storageKey
            assertTrue(dao.hasPendingLegacy())
            assertEquals(listOf(FavoriteEntity(legacyId, "series", "42", 100L)), dao.observeFavorites(legacyId, "series").first())
            assertEquals(
                listOf(PlaybackProgressEntity(legacyId, "series", "episode-1", "42", "Une histoire", null, "mp4", 90_000L, 2_400_000L, 200L)),
                dao.observeProgress(legacyId, "series").first(),
            )
            assertEquals(LastPlaybackEntity(legacyId, "live", "7", 300L), dao.observeLastPlayback(legacyId, "live").first())
            assertEquals(emptyList<String>(), dao.observeWatchedEpisodeIds(legacyId).first())
        }
    }

    @Test
    fun userLibrarySchemaVersionTwoKeepsHistoryPendingUntilExplicitClaim() = runBlocking {
        userHelper.createDatabase(USER_DATABASE_V2_NAME, 2).use { database ->
            database.execSQL("INSERT INTO favorites VALUES ('movies', '51', 101)")
            database.execSQL("INSERT INTO playback_progress VALUES ('movies', '51', NULL, 'Un film', 'https://example.com/film.jpg', NULL, 125000, 5400000, 201)")
            database.execSQL("INSERT INTO last_playback VALUES ('live', '8', 301)")
            database.execSQL("INSERT INTO watched_episodes VALUES ('episode-2', '43', 401)")
        }
        migrateUser(USER_DATABASE_V2_NAME)

        val chloeId = ProfileId.Chloe.storageKey
        val florianId = ProfileId.Florian.storageKey
        withUserDatabase(USER_DATABASE_V2_NAME) { database ->
            val dao = database.userLibraryDao()
            assertTrue(dao.hasPendingLegacy())
            assertEquals(emptyList<FavoriteEntity>(), dao.observeFavorites(chloeId, "movies").first())
            assertEquals(emptyList<String>(), dao.observeWatchedEpisodeIds(florianId).first())
            // Going back from the prompt leaves this database pending.
        }

        withUserDatabase(USER_DATABASE_V2_NAME) { database ->
            val dao = database.userLibraryDao()
            assertTrue(dao.hasPendingLegacy())
            assertEquals(LegacyClaimResult.Claimed, dao.claimLegacy(chloeId))
            assertFalse(dao.hasPendingLegacy())
            assertEquals(LegacyClaimResult.NoPendingHistory, dao.claimLegacy(florianId))
            assertEquals(listOf(FavoriteEntity(chloeId, "movies", "51", 101L)), dao.observeFavorites(chloeId, "movies").first())
            assertEquals(
                listOf(PlaybackProgressEntity(chloeId, "movies", "51", null, "Un film", "https://example.com/film.jpg", null, 125_000L, 5_400_000L, 201L)),
                dao.observeProgress(chloeId, "movies").first(),
            )
            assertEquals(LastPlaybackEntity(chloeId, "live", "8", 301L), dao.observeLastPlayback(chloeId, "live").first())
            database.openHelper.readableDatabase.query("SELECT profileId, episodeId, seriesId, watchedAtMillis FROM watched_episodes").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals(chloeId, cursor.getString(0))
                assertEquals("episode-2", cursor.getString(1))
                assertEquals("43", cursor.getString(2))
                assertEquals(401L, cursor.getLong(3))
            }
        }
    }

    @Test
    fun userVersionThreePreservesProfileOwnershipAndDistinctWatchedSeries() = runBlocking {
        userHelper.createDatabase(USER_DATABASE_V3_NAME, 3).use { db ->
            db.execSQL("INSERT INTO favorites VALUES ('chloe', 'series', '42', 100)")
            db.execSQL("INSERT INTO playback_progress VALUES ('florian', 'movies', '51', NULL, 'Un film', NULL, NULL, 125000, 5400000, 201)")
            db.execSQL("INSERT INTO last_playback VALUES ('chloe', 'live', '7', 300)")
            db.execSQL(
                """INSERT INTO watched_episodes VALUES
                    ('chloe','a','42',400), ('chloe','b','42',401), ('florian','a','43',402)""",
            )
        }
        migrateUser(USER_DATABASE_V3_NAME)
        withUserDatabase(USER_DATABASE_V3_NAME) { db ->
            val dao = db.userLibraryDao()
            val chloe = ProfileId.Chloe.storageKey
            val florian = ProfileId.Florian.storageKey
            assertFalse(dao.hasPendingLegacy())
            assertEquals(FavoriteEntity(chloe, "series", "42", 100L), dao.favorite(chloe, "series", "42"))
            assertNull(dao.favorite(florian, "series", "42"))
            assertEquals(
                PlaybackProgressEntity(florian, "movies", "51", null, "Un film", null, null, 125_000L, 5_400_000L, 201L),
                dao.progress(florian, "movies", "51"),
            )
            assertEquals(LastPlaybackEntity(chloe, "live", "7", 300L), dao.observeLastPlayback(chloe, "live").first())
            assertEquals(setOf("a", "b"), dao.observeWatchedEpisodeIds(chloe).first().toSet())
            assertEquals(listOf("42"), dao.observeWatchedSeriesIds(chloe).first())
            assertEquals(listOf("43"), dao.observeWatchedSeriesIds(florian).first())
        }
    }

    private fun migrateMedia() {
        mediaHelper.runMigrationsAndValidate(
            MEDIA_DATABASE_NAME, PopcornMediaDatabase.VERSION, true, *PopcornMediaDatabase.migrations,
        ).close()
    }

    private fun migrateUser(name: String) {
        userHelper.runMigrationsAndValidate(
            name, PopcornUserDatabase.VERSION, true, *PopcornUserDatabase.migrations,
        ).close()
    }

    private suspend fun withMediaDatabase(test: suspend (PopcornMediaDatabase) -> Unit) {
        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornMediaDatabase::class.java, MEDIA_DATABASE_NAME,
        ).addMigrations(*PopcornMediaDatabase.migrations).build()
        try {
            test(database)
        } finally {
            database.close()
        }
    }

    private suspend fun withUserDatabase(name: String, test: suspend (PopcornUserDatabase) -> Unit) {
        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(), PopcornUserDatabase::class.java, name,
        ).addMigrations(*PopcornUserDatabase.migrations).build()
        try {
            test(database)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val LIVE_DATABASE_NAME = "migration-live.db"
        const val MEDIA_DATABASE_NAME = "migration-media.db"
        const val USER_DATABASE_V1_NAME = "migration-user-v1.db"
        const val USER_DATABASE_V2_NAME = "migration-user-v2.db"
        const val USER_DATABASE_V3_NAME = "migration-user-v3.db"
    }
}
