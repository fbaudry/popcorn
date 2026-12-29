package com.popcorn.live.di

import android.content.Context
import com.popcorn.live.catalog.CatalogPreparation
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.config.XtreamConnectionConfig
import com.popcorn.live.config.accountKey
import com.popcorn.live.user.LibraryItemKind
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class InitialCatalogSyncTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val account = XtreamConnectionConfig("https://example.test", "viewer", "test")
    private val preferences = context.getSharedPreferences("popcorn_catalog_${account.accountKey()}", Context.MODE_PRIVATE)
    private val requests = mutableListOf<String>()
    private val fullImport = listOf(
        "get_live_categories", "get_live_streams", "get_vod_categories",
        "get_vod_streams", "get_series_categories", "get_series",
    )
    private var categoriesOnly = false
    private var liveName = "Station 12"
    private var failure: String? = null
    private val client = createDirectHttpClient().newBuilder().addInterceptor { chain ->
        val request = chain.request()
        val action = request.url.queryParameter("action")
        if (action != null) requests.add(action)
        val body = when (action) {
            null -> """{"user_info":{"auth":1,"status":"Active"}}"""
            "get_series_categories" -> if (categoriesOnly) {
                """[{"category_id":"9","category_name":"Aventure"}]"""
            } else "[]"
            "get_live_streams" -> """[{"stream_id":12,"name":"$liveName","stream_type":"live"}]"""
            "get_vod_streams" -> """[{"stream_id":23,"name":"Le voyage"}]"""
            else -> "[]"
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(if (action != null && action == failure) 503 else 200).message("Response")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()

    @Before
    fun resetCatalog() {
        preferences.edit().clear().commit()
        context.getSharedPreferences("popcorn_xtream_config", Context.MODE_PRIVATE).edit().clear().commit()
        context.deleteDatabase("popcorn.db")
        context.deleteDatabase("popcorn-media.db")
        context.deleteDatabase("popcorn-user.db")
    }

    @Test
    fun liveClassificationSurvivesRestartAndFailedRefreshAndFollowsTheNextSuccessfulImport() = runTest {
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(account)
        val services = requireNotNull(container.services.value)
        liveName = "FR| Canal+ HD"
        services.initialSync.prepare()
        val channel = services.liveCatalogRepository.channels.first().single()
        assertEquals("Généralistes", channel.popcornCategory)
        assertEquals("fra", channel.popcornLanguage)
        requests.clear()
        val restarted = requireNotNull(AppContainer(context, httpClient = client).services.value)
        val live = restarted.liveCatalogRepository
        live.refresh(force = false)
        assertTrue(requests.isEmpty())
        assertEquals(channel, live.channels.first().single())

        liveName = "FR| TFX"
        failure = "get_live_streams"
        live.refresh()
        assertEquals(channel, live.channels.first().single())
        failure = null
        live.refresh()
        val updated = live.channels.first().single()
        assertEquals(channel.streamId, updated.streamId)
        assertEquals("Divertissement", updated.popcornCategory)
        assertEquals(null, updated.popcornLanguage)
    }

    @Test
    fun concurrentObserversShareOneImportAndAnEmptySeriesCatalogIsComplete() = runTest {
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(account)
        val services = requireNotNull(container.services.value)
        val login = async { services.initialSync.prepare() }
        val profile = async { services.initialSync.prepare() }
        login.await()
        profile.await()

        assertEquals(CatalogPreparation.Ready, services.initialSync.state.value)
        assertEquals(fullImport, requests)
        val completed = preferences.getLong("initialSyncCompletedAt", 0)
        assertTrue(completed > 0)
        val restarted = requireNotNull(AppContainer(context, httpClient = client).services.value)
        restarted.initialSync.prepare()
        assertEquals(CatalogPreparation.Ready, restarted.initialSync.state.value)
        assertEquals(completed, preferences.getLong("initialSyncCompletedAt", 0))
        assertEquals(fullImport, requests)
    }

    @Test
    fun partialUpgradeAndFailedLastStepAlwaysRestartWithLiveWithoutLosingFavorites() = runTest {
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(account)
        val services = requireNotNull(container.services.value)
        services.liveCatalogRepository.refresh()
        services.userLibraryRepository.toggleFavorite(LibraryItemKind.Live, "12")
        requests.clear()
        failure = "get_series"
        services.initialSync.prepare()

        assertEquals(CatalogPreparation.Failed, services.initialSync.state.value)
        assertFalse(preferences.contains("initialSyncCompletedAt"))
        assertEquals(fullImport, requests)
        assertEquals("Le voyage", services.mediaCatalogRepository.item(MediaKind.Movies, 23)?.name)

        failure = null
        requests.clear()
        val restarted = requireNotNull(AppContainer(context, httpClient = client).services.value)
        restarted.initialSync.prepare()
        assertEquals(fullImport, requests)
        assertEquals(CatalogPreparation.Ready, restarted.initialSync.state.value)
        assertEquals(setOf("12"), restarted.userLibraryRepository.favorites(LibraryItemKind.Live).first())
    }

    @Test
    fun categoriesWithoutTitlesDoNotValidateAFirstImportAndRetryStartsAtLive() = runTest {
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(account)
        val services = requireNotNull(container.services.value)
        categoriesOnly = true
        services.initialSync.prepare()
        assertEquals(CatalogPreparation.Failed, services.initialSync.state.value)
        assertFalse(preferences.contains("initialSyncCompletedAt"))
        assertEquals(null, services.mediaCatalogRepository.metadata(MediaKind.Series).first().lastSuccessfulRefreshAt)
        categoriesOnly = false
        requests.clear()
        services.initialSync.prepare()
        assertEquals(fullImport, requests)
        assertEquals(CatalogPreparation.Ready, services.initialSync.state.value)
    }

    @Test
    fun completedAccountStaysAvailableWhenRefreshFailsAndAnotherAccountIsIncomplete() = runTest {
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(account)
        val first = requireNotNull(container.services.value)
        first.initialSync.prepare()
        val completed = preferences.getLong("initialSyncCompletedAt", 0)
        assertTrue(completed > 0)

        failure = "get_live_streams"
        first.liveCatalogRepository.refresh()
        container.saveXtreamConnectionConfig(account.copy(username = "second"))
        val second = requireNotNull(container.services.value)
        second.initialSync.prepare()
        assertEquals(CatalogPreparation.Failed, second.initialSync.state.value)
        assertTrue(second.liveCatalogRepository.channels.first().isEmpty())

        requests.clear()
        container.saveXtreamConnectionConfig(account)
        val original = requireNotNull(container.services.value)
        original.initialSync.prepare()
        assertTrue(requests.isEmpty())
        assertEquals(CatalogPreparation.Ready, original.initialSync.state.value)
        assertEquals(completed, preferences.getLong("initialSyncCompletedAt", 0))
        assertEquals(12, original.liveCatalogRepository.channels.first().single().streamId)
    }

    @Test
    fun completeLegacyCatalogIsAdoptedLocallyAndAnInterruptedImportCannotBeMistakenForIt() = runTest {
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(account)
        val services = requireNotNull(container.services.value)
        services.liveCatalogRepository.refresh()
        services.mediaCatalogRepository.refresh(MediaKind.Movies)
        services.mediaCatalogRepository.refresh(MediaKind.Series)
        val movieDate = services.mediaCatalogRepository.metadata(MediaKind.Movies).first().lastSuccessfulRefreshAt
        requests.clear()
        services.initialSync.prepare()
        assertTrue(requests.isEmpty())
        assertEquals(CatalogPreparation.Ready, services.initialSync.state.value)
        assertEquals(movieDate, services.mediaCatalogRepository.metadata(MediaKind.Movies).first().lastSuccessfulRefreshAt)
        assertTrue(preferences.contains("initialSyncCompletedAt"))

        // Process death between the last Room commit and recording completion.
        preferences.edit().remove("initialSyncCompletedAt").putBoolean("initialSyncInProgress", true).commit()
        val restarted = requireNotNull(AppContainer(context, httpClient = client).services.value)
        restarted.initialSync.prepare()
        assertEquals(fullImport, requests)
        assertFalse(preferences.contains("initialSyncInProgress"))
        assertTrue(preferences.contains("initialSyncCompletedAt"))
    }
}
