package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamAccountResponseDto
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamLiveCategoryDto
import com.popcorn.live.xtream.XtreamLiveStreamDto
import com.popcorn.live.xtream.XtreamMediaCategoryDto
import com.popcorn.live.xtream.XtreamSeriesDto
import com.popcorn.live.xtream.XtreamSeriesEpisodeDto
import com.popcorn.live.xtream.XtreamSeriesInfoDto
import com.popcorn.live.xtream.XtreamSeriesInfoResponseDto
import com.popcorn.live.xtream.XtreamVodInfoResponseDto
import com.popcorn.live.xtream.XtreamVodStreamDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class MediaCatalogRepositoryTest {
    @Test
    fun categoryReadsLimitWorkAndPropagateCancellationWithoutOpeningTheCatalog() = runTest {
        val opaque = "category:01/'?"
        val kind = MediaKind.Series
        val limits = mutableListOf<Int>()
        var ids = emptyList<String>()
        val store = object : MediaCatalogStore by FakeMediaCatalogStore() {
            override fun items(kind: MediaKind) = error("Unexpected title scan")
            override suspend fun categoryPreview(kind: MediaKind, categoryId: String, limit: Int): List<MediaItem> {
                assertEquals(MediaKind.Series, kind)
                assertEquals(opaque, categoryId)
                limits += limit
                if (limit == 1) throw CancellationException()
                error("Unavailable")
            }
            override suspend fun categorySamples(kind: MediaKind, categoryIds: List<String>): Map<String, List<MediaItem>> {
                ids = categoryIds
                error("Unavailable")
            }
        }
        val repository = MediaCatalogRepository(FakeMediaXtreamApi(), store)
        assertEquals(emptyList<MediaItem>(), repository.categoryPreview(kind, opaque, 0))
        assertEquals(emptyList<MediaItem>(), repository.categoryPreview(kind, opaque, 60))
        assertEquals(emptyMap<String, List<MediaItem>>(), repository.categorySamples(kind, List(100) { opaque } + List(99) { "0$it" }))
        assertEquals(listOf(opaque) + List(63) { "0$it" }, ids)
        try {
            repository.categoryPreview(kind, opaque, 1)
            fail("Cancellation must escape the preview reader")
        } catch (_: CancellationException) {
            assertEquals(listOf(8, 1), limits)
        }
    }

    @Test
    fun programmeMatchHydratesOnlyTheSelectedTitleAfterScanning() = runTest {
        val earlier = MediaItem(900, MediaKind.Movies, "Ciel (2025)", "1", null, null, null, null, null, "mp4", 2)
        val later = earlier.copy(id = 100, sortOrder = 20)
        val hydrated = earlier.copy(plot = "Synopsis de test")
        val reads = mutableListOf<Pair<MediaKind, Int>>()
        val store = object : MediaCatalogStore by FakeMediaCatalogStore() {
            override fun items(kind: MediaKind) = error("The grid should not be loaded for a programme match")
            override suspend fun scanTitles(kind: MediaKind, consume: (MediaItem) -> Unit) {
                assertEquals(MediaKind.Movies, kind)
                consume(later)
                consume(earlier)
            }
            override suspend fun item(kind: MediaKind, id: Int): MediaItem? {
                reads += kind to id
                return hydrated.takeIf { it.kind == kind && it.id == id }
            }
        }
        val repository = MediaCatalogRepository(FakeMediaXtreamApi(), store)

        assertEquals(hydrated, repository.programmeMatch("Ciel (2025)").first())
        assertEquals(listOf(MediaKind.Movies to 900), reads)
    }

    @Test
    fun refreshMoviesStoresCategoriesAndItems() = runTest {
        val store = FakeMediaCatalogStore()
        val repository = MediaCatalogRepository(
            api = FakeMediaXtreamApi(
                vodCategories = listOf(XtreamMediaCategoryDto(categoryId = "10", categoryName = " Movies ")),
                vodStreams = listOf(
                    XtreamVodStreamDto(
                        name = "|FR| Movie One",
                        streamId = 42,
                        streamIcon = "https://example.com/movie.jpg",
                        categoryId = JsonPrimitive("10"),
                        containerExtension = "mkv",
                    ),
                ),
            ),
            store = store,
            clock = { 1234L },
        )

        val result = repository.refresh(MediaKind.Movies)

        assertEquals(RefreshResult.Success(refreshedAtMillis = 1234L), result)
        assertEquals(listOf(MediaCategory("10", "Movies", MediaKind.Movies, 0)), store.movieCategories.value)
        assertEquals(
            listOf(
                MediaItem(
                    id = 42,
                    kind = MediaKind.Movies,
                    name = "|FR| Movie One",
                    categoryId = "10",
                    posterUrl = "https://example.com/movie.jpg",
                    plot = null,
                    genre = null,
                    rating = null,
                    releaseDate = null,
                    containerExtension = "mkv",
                    sortOrder = 0,
                ),
            ),
            store.movieItems.value,
        )
        assertEquals(CatalogMetadata(lastSuccessfulRefreshAt = 1234L), store.movieMetadata.value)
    }

    @Test
    fun refreshSeriesStoresCategoriesAndItems() = runTest {
        val store = FakeMediaCatalogStore()
        val repository = MediaCatalogRepository(
            api = FakeMediaXtreamApi(
                seriesCategories = listOf(XtreamMediaCategoryDto(categoryId = "20", categoryName = " Shows ")),
                series = listOf(
                    XtreamSeriesDto(
                        name = "[FR] Show One",
                        seriesId = 99,
                        cover = "https://example.com/show.jpg",
                        plot = "A plot",
                        genre = "Drama",
                        categoryId = JsonPrimitive("20"),
                    ),
                ),
            ),
            store = store,
            clock = { 4321L },
        )

        val result = repository.refresh(MediaKind.Series)

        assertEquals(RefreshResult.Success(refreshedAtMillis = 4321L), result)
        assertEquals(listOf(MediaCategory("20", "Shows", MediaKind.Series, 0)), store.seriesCategories.value)
        assertEquals("|FR| Show One", store.seriesItems.value.single().name)
        assertEquals("A plot", store.seriesItems.value.single().plot)
        assertEquals(CatalogMetadata(lastSuccessfulRefreshAt = 4321L), store.seriesMetadata.value)
    }

    @Test
    fun emptyTitlesWithCategoriesKeepThePreviousCatalogAndRetryOnReopen() = runTest {
        for (kind in MediaKind.entries) {
            val store = FakeMediaCatalogStore()
            val category = MediaCategory("10", "Découverte", kind, 0)
            val item = MediaItem(42, kind, "Le voyage", "10", null, null, null, null, null, null, 0)
            store.replaceCatalog(kind, listOf(category), listOf(item), 1_000L)
            val incoming = listOf(XtreamMediaCategoryDto(categoryId = "20", categoryName = "Nouveautés"))
            val empty = FakeMediaXtreamApi(vodCategories = incoming, seriesCategories = incoming)
            val failed = MediaCatalogRepository(empty, store) { 2_000L }.refresh(kind)

            assertEquals(RefreshResult.Failure("Catalogue reçu sans titres"), failed)
            assertEquals(listOf(category), store.categories(kind).first())
            assertEquals(listOf(item), store.items(kind).first())
            assertEquals(CatalogMetadata(1_000L, "Catalogue reçu sans titres"), store.metadata(kind).first())

            val recovered = FakeMediaXtreamApi(
                vodCategories = incoming,
                seriesCategories = incoming,
                vodStreams = listOf(XtreamVodStreamDto(streamId = 43, name = "Retour")),
                series = listOf(XtreamSeriesDto(seriesId = 43, name = "Retour")),
            )
            val repository = MediaCatalogRepository(recovered, store) { 3_000L }
            assertEquals(RefreshResult.Success(3_000L), repository.refresh(kind, force = false))
            assertEquals(listOf(43), store.items(kind).first().map { it.id })
            assertEquals(CatalogMetadata(lastSuccessfulRefreshAt = 3_000L), store.metadata(kind).first())
        }
    }

    @Test
    fun previouslyCachedCategoriesWithoutTitlesAreRetriedBeforeExpiry() = runTest {
        val store = FakeMediaCatalogStore()
        val category = MediaCategory("10", "Films", MediaKind.Movies, 0)
        store.replaceCatalog(MediaKind.Movies, listOf(category), emptyList(), 1_000L)
        val api = FakeMediaXtreamApi(vodStreams = listOf(XtreamVodStreamDto(streamId = 42, name = "Le voyage")))
        val repository = MediaCatalogRepository(api, store) { 2_000L }

        assertEquals(RefreshResult.Success(2_000L), repository.refresh(MediaKind.Movies, force = false))
        assertEquals(listOf(42), store.movieItems.value.map { it.id })
    }

    @Test
    fun firstEmptyAccountIsValidAndDoesNotTriggerRepeatedAutomaticRefreshes() = runTest {
        for (kind in MediaKind.entries) {
            val store = FakeMediaCatalogStore()
            var now = 1_000L
            val repository = MediaCatalogRepository(FakeMediaXtreamApi(), store) { now }
            assertEquals(RefreshResult.Success(1_000L), repository.refresh(kind))
            now += 1_000L
            assertEquals(RefreshResult.Success(1_000L), repository.refresh(kind, force = false))
            assertEquals(emptyList<MediaItem>(), store.items(kind).first())
            assertEquals(CatalogMetadata(lastSuccessfulRefreshAt = 1_000L), store.metadata(kind).first())
        }
    }

    @Test
    fun automaticRefreshUsesFreshnessForEachCatalogIndependently() = runTest {
        val store = FakeMediaCatalogStore()
        store.movieMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = 28_000_000L)
        store.seriesMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = 1_000L)
        val repository = MediaCatalogRepository(FakeMediaXtreamApi(), store, clock = { 29_000_000L })

        repository.refresh(MediaKind.Movies, force = false)
        repository.refresh(MediaKind.Series, force = false)

        assertEquals(28_000_000L, store.movieMetadata.value.lastSuccessfulRefreshAt)
        assertEquals(29_000_000L, store.seriesMetadata.value.lastSuccessfulRefreshAt)
    }

    @Test
    fun moviesRefreshOnlyAfterTwelveHoursUnlessForced() = runTest {
        val syncedAt = 1_000L
        var now = syncedAt + 12 * 60 * 60 * 1000L
        val store = FakeMediaCatalogStore()
        store.movieMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = syncedAt)
        val repository = MediaCatalogRepository(FakeMediaXtreamApi(), store, clock = { now })

        repository.refresh(MediaKind.Movies, force = false)
        assertEquals(syncedAt, store.movieMetadata.value.lastSuccessfulRefreshAt)

        now++
        repository.refresh(MediaKind.Movies, force = false)
        assertEquals(now, store.movieMetadata.value.lastSuccessfulRefreshAt)

        now++
        repository.refresh(MediaKind.Movies)
        assertEquals(now, store.movieMetadata.value.lastSuccessfulRefreshAt)
    }

    @Test
    fun loadsSeriesDetailsOnDemand() = runTest {
        val repository = MediaCatalogRepository(
            api = FakeMediaXtreamApi(
                seriesInfo = XtreamSeriesInfoResponseDto(
                    info = XtreamSeriesInfoDto(name = "Show One", cover = "https://example.com/show.jpg"),
                    episodes = mapOf(
                        "1" to listOf(
                            XtreamSeriesEpisodeDto(
                                id = JsonPrimitive("ep-1"),
                                title = "Pilot",
                                episodeNumber = JsonPrimitive(1),
                                containerExtension = "mp4",
                            ),
                        ),
                    ),
                ),
            ),
            store = FakeMediaCatalogStore(),
        )

        val details = repository.seriesDetails(
            MediaItem(
                id = 99,
                kind = MediaKind.Series,
                name = "Fallback",
                categoryId = "20",
                posterUrl = null,
                plot = null,
                genre = null,
                rating = null,
                releaseDate = null,
                containerExtension = null,
                sortOrder = 0,
            ),
        )

        assertEquals("Show One", details.name)
        assertEquals("ep-1", details.episodes.single().id)
        assertEquals("Pilot", details.episodes.single().title)
    }

    @Test
    fun refreshCancellationIsRethrownAndDoesNotPersistError() = runTest {
        val store = FakeMediaCatalogStore().apply {
            movieMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = 42L)
        }
        val repository = MediaCatalogRepository(
            api = CancellingMediaXtreamApi(),
            store = store,
        )

        try {
            repository.refresh(MediaKind.Movies)
            fail("Expected CancellationException")
        } catch (cancellation: CancellationException) {
            assertEquals("cancelled", cancellation.message)
        }

        assertEquals(CatalogMetadata(lastSuccessfulRefreshAt = 42L), store.movieMetadata.value)
    }
}

private class FakeMediaCatalogStore : MediaCatalogStore {
    val movieCategories = MutableStateFlow<List<MediaCategory>>(emptyList())
    val seriesCategories = MutableStateFlow<List<MediaCategory>>(emptyList())
    val movieItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val seriesItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val movieMetadata = MutableStateFlow(CatalogMetadata())
    val seriesMetadata = MutableStateFlow(CatalogMetadata())

    override fun categories(kind: MediaKind) = when (kind) {
        MediaKind.Movies -> movieCategories
        MediaKind.Series -> seriesCategories
    }

    override fun items(kind: MediaKind) = when (kind) {
        MediaKind.Movies -> movieItems
        MediaKind.Series -> seriesItems
    }

    override fun metadata(kind: MediaKind) = when (kind) {
        MediaKind.Movies -> movieMetadata
        MediaKind.Series -> seriesMetadata
    }

    override suspend fun replaceCatalog(
        kind: MediaKind,
        categories: List<MediaCategory>,
        items: List<MediaItem>,
        refreshedAtMillis: Long,
    ) {
        when (kind) {
            MediaKind.Movies -> {
                movieCategories.value = categories
                movieItems.value = items
                movieMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = refreshedAtMillis)
            }
            MediaKind.Series -> {
                seriesCategories.value = categories
                seriesItems.value = items
                seriesMetadata.value = CatalogMetadata(lastSuccessfulRefreshAt = refreshedAtMillis)
            }
        }
    }

    override suspend fun recordRefreshError(kind: MediaKind, message: String) {
        when (kind) {
            MediaKind.Movies -> movieMetadata.value = movieMetadata.value.copy(lastRefreshError = message)
            MediaKind.Series -> seriesMetadata.value = seriesMetadata.value.copy(lastRefreshError = message)
        }
    }
}

private class FakeMediaXtreamApi(
    private val vodCategories: List<XtreamMediaCategoryDto> = emptyList(),
    private val vodStreams: List<XtreamVodStreamDto> = emptyList(),
    private val seriesCategories: List<XtreamMediaCategoryDto> = emptyList(),
    private val series: List<XtreamSeriesDto> = emptyList(),
    private val seriesInfo: XtreamSeriesInfoResponseDto = XtreamSeriesInfoResponseDto(),
) : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto = XtreamAccountResponseDto()
    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> = emptyList()
    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> = emptyList()
    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = vodCategories
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = vodStreams
    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto = XtreamVodInfoResponseDto()
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = seriesCategories
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = series
    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto = seriesInfo
}

private class CancellingMediaXtreamApi : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto = XtreamAccountResponseDto()
    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> = emptyList()
    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> = emptyList()
    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = throw CancellationException("cancelled")
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = emptyList()
    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto = XtreamVodInfoResponseDto()
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = emptyList()
    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto = XtreamSeriesInfoResponseDto()
}
