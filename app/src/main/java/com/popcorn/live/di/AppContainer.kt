package com.popcorn.live.di

import android.content.Context
import com.popcorn.live.BuildConfig
import com.popcorn.live.cache.PopcornDatabase
import com.popcorn.live.cache.PopcornMediaDatabase
import com.popcorn.live.cache.PopcornUserDatabase
import com.popcorn.live.cache.RoomLiveCatalogStore
import com.popcorn.live.cache.RoomMediaCatalogStore
import com.popcorn.live.cache.RoomUserLibraryStore
import com.popcorn.live.cache.UserLibraryDao
import com.popcorn.live.catalog.LiveCatalogRepository
import com.popcorn.live.catalog.LiveProgrammeRepository
import com.popcorn.live.catalog.MediaCatalogRepository
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.config.LivePreviewPreferences
import com.popcorn.live.config.SharedPreferencesXtreamConnectionConfigRepository
import com.popcorn.live.config.XtreamConnectionConfig
import com.popcorn.live.config.accountKey
import com.popcorn.live.sports.SportsRepository
import com.popcorn.live.user.UserLibraryRepository
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.xtream.OkHttpXtreamApi
import com.popcorn.live.xtream.XtreamConnectionException
import com.popcorn.live.xtream.verifyXtreamAccount
import com.popcorn.live.xtream.XtreamUrlFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.Proxy
import java.util.concurrent.TimeUnit

internal fun createDirectHttpClient(): OkHttpClient =
    OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .build()

class AppContainer(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val httpClient: OkHttpClient = createDirectHttpClient(),
) {
    val xtreamConnectionConfigRepository = SharedPreferencesXtreamConnectionConfigRepository(context)
    val livePreviewPreferences = LivePreviewPreferences(context)

    private val accountDatabases = mutableMapOf<String, AccountDatabases>()
    private val connectionClient = httpClient.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build()
    private val configSaveMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private val sportsRepository = SportsRepository(
        client = httpClient.newBuilder().callTimeout(7, TimeUnit.SECONDS).followRedirects(false).build(),
        json = json,
        dispatcher = ioDispatcher,
        footballKey = BuildConfig.FOOTBALL_API_KEY,
        listingsKey = BuildConfig.SPORTS_LISTINGS_KEY,
    )

    private val activeServices = MutableStateFlow(
        xtreamConnectionConfigRepository.config.value?.let { createXtreamServices(it, urlFactory(it)) },
    )
    val services = activeServices.asStateFlow()

    suspend fun saveXtreamConnectionConfig(
        config: XtreamConnectionConfig,
        onCommitStarted: () -> Unit = {},
    ) = configSaveMutex.withLock {
        val normalizedConfig = config.normalized()
        if (!normalizedConfig.isValid) {
            throw XtreamConnectionException("Renseigne l’URL, l’identifiant et le mot de passe Xtream.")
        }
        val url = normalizedConfig.baseUrl.toHttpUrlOrNull()
        if (url == null || url.query != null || url.fragment != null ||
            url.username.isNotEmpty() || url.password.isNotEmpty()
        ) {
            throw XtreamConnectionException("Renseigne une URL de serveur HTTP ou HTTPS valide.")
        }
        val urlFactory = urlFactory(normalizedConfig)
        val api = OkHttpXtreamApi(urlFactory, connectionClient, json, ioDispatcher)
        verifyXtreamAccount(api::accountForConnectionCheck)
        if (normalizedConfig == xtreamConnectionConfigRepository.config.value) return@withLock

        currentCoroutineContext().ensureActive()
        val newServices = createXtreamServices(normalizedConfig, urlFactory)
        currentCoroutineContext().ensureActive()
        onCommitStarted()
        withContext(NonCancellable) {
            xtreamConnectionConfigRepository.save(normalizedConfig)
            activeServices.value = newServices
        }
    }

    private fun urlFactory(config: XtreamConnectionConfig) = XtreamUrlFactory(
        baseUrl = config.baseUrl,
        username = config.username,
        password = config.password,
    )

    private fun createXtreamServices(config: XtreamConnectionConfig, urlFactory: XtreamUrlFactory): XtreamServices {
        val suffix = xtreamConnectionConfigRepository.databaseSuffix(config)
        val databases = accountDatabases.getOrPut(suffix) {
            AccountDatabases(
                live = PopcornDatabase.create(context, suffix),
                media = PopcornMediaDatabase.create(context, suffix),
                user = PopcornUserDatabase.create(context, suffix),
            )
        }
        val xtreamApi = OkHttpXtreamApi(
            urlFactory = urlFactory,
            client = httpClient,
            json = json,
            ioDispatcher = ioDispatcher,
        )

        val liveCatalogDao = databases.live.liveCatalogDao()
        val mediaCatalogDao = databases.media.mediaCatalogDao()
        val mediaBrowseDao = databases.media.mediaBrowseDao()
        return XtreamServices(
            liveCatalogRepository = LiveCatalogRepository(
                api = xtreamApi,
                store = RoomLiveCatalogStore(liveCatalogDao),
            ),
            mediaCatalogRepository = MediaCatalogRepository(
                api = xtreamApi,
                store = RoomMediaCatalogStore(mediaCatalogDao, mediaBrowseDao),
            ),
            liveProgrammeRepository = LiveProgrammeRepository(api = xtreamApi, dispatcher = ioDispatcher),
            xtreamUrlFactory = urlFactory,
            sportsRepository = sportsRepository,
            accountKey = config.accountKey(),
            userLibraryDao = databases.user.userLibraryDao(),
            liveArtworkUrls = liveCatalogDao::artworkUrls,
            mediaArtworkUrls = { kind, limit -> mediaBrowseDao.artworkUrls(kind.storageKey, limit) },
        )
    }
}

private data class AccountDatabases(
    val live: PopcornDatabase,
    val media: PopcornMediaDatabase,
    val user: PopcornUserDatabase,
)

data class XtreamServices(
    val liveCatalogRepository: LiveCatalogRepository,
    val mediaCatalogRepository: MediaCatalogRepository,
    val xtreamUrlFactory: XtreamUrlFactory,
    val liveProgrammeRepository: LiveProgrammeRepository,
    val accountKey: String,
    private val userLibraryDao: UserLibraryDao,
    internal val liveArtworkUrls: suspend (Int) -> List<String>,
    internal val mediaArtworkUrls: suspend (MediaKind, Int) -> List<String>,
    internal val sportsRepository: SportsRepository? = null,
) {
    val userLibraryRepository = library(LibraryOwner.Legacy)

    internal fun library(owner: LibraryOwner) = UserLibraryRepository(RoomUserLibraryStore(userLibraryDao, owner))
}
