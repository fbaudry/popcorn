package com.popcorn.live.di

import android.content.Context
import com.popcorn.live.cache.LegacyClaimResult
import com.popcorn.live.config.XtreamConnectionConfig
import com.popcorn.live.user.AccountProfiles
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.user.ViewerProfile
import com.popcorn.live.xtream.XtreamConnectionException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("popcorn_profiles", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("popcorn_xtream_config", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        context.deleteDatabase("popcorn.db")
        context.deleteDatabase("popcorn-media.db")
        context.deleteDatabase("popcorn-user.db")
    }

    @Test
    fun httpClientBypassesSystemProxy() {
        assertEquals(Proxy.NO_PROXY, createDirectHttpClient().proxy)
    }

    @Test
    fun missingConfigDoesNotCreateXtreamServices() {
        val container = AppContainer(context)

        assertNull(container.services.value)
    }

    @Test
    fun savedConfigCreatesXtreamUrlFactory() = runTest {
        val container = AppContainer(context, httpClient = accountClient { 1 })

        container.saveXtreamConnectionConfig(
            XtreamConnectionConfig(
                baseUrl = " https://iptv.example.com/// ",
                username = "Mike",
                password = "1234",
            ),
        )

        assertEquals(
            "https://iptv.example.com/live/Mike/1234/42.m3u8",
            container.services.value?.xtreamUrlFactory?.hlsPlaybackUrl(streamId = 42),
        )
    }

    @Test
    fun rejectedCredentialsDoNotReplaceActiveServicesOrPersist() = runTest {
        val container = AppContainer(context, httpClient = accountClient { password -> if (password == "ok") 1 else 0 })
        val original = XtreamConnectionConfig("https://iptv.example.com", "Mike", "ok")
        container.saveXtreamConnectionConfig(original)
        val services = container.services.value

        val result = runCatching { container.saveXtreamConnectionConfig(original.copy(password = "bad")) }

        assertEquals("Identifiant ou mot de passe Xtream refusé.", (result.exceptionOrNull() as XtreamConnectionException).message)
        assertEquals(original, AppContainer(context).xtreamConnectionConfigRepository.config.value)
        assertSame(services, container.services.value)
    }

    @Test
    fun networkFailureAndTimeoutAreNotReportedAsInvalidCredentials() = runTest {
        val client = createDirectHttpClient().newBuilder().addInterceptor { chain ->
            if (chain.request().url.host == "offline.example.org") throw UnknownHostException()
            throw SocketTimeoutException()
        }.build()
        val container = AppContainer(context, httpClient = client)
        val config = XtreamConnectionConfig("https://offline.example.org", "viewer", "demo")
        val offline = runCatching { container.saveXtreamConnectionConfig(config) }.exceptionOrNull()
        assertEquals(
            "Impossible de joindre le serveur Xtream. Vérifie l’adresse et ta connexion.",
            (offline as XtreamConnectionException).message,
        )
        val timeout = runCatching {
            container.saveXtreamConnectionConfig(config.copy(baseUrl = "https://slow.example.org"))
        }.exceptionOrNull()
        assertEquals(
            "Le serveur a mis trop de temps à répondre. Réessaie.",
            (timeout as XtreamConnectionException).message,
        )
        assertNull(AppContainer(context).xtreamConnectionConfigRepository.config.value)
    }

    @Test
    fun immediateRetryHeaderCannotSubmitTheSameLoginTwice() = runTest {
        MockWebServer().use { portal ->
            portal.start()
            portal.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
            portal.enqueue(MockResponse.Builder().body("""{"user_info":{"auth":1,"status":"Active"}}""").build())
            val container = AppContainer(context)
            val config = XtreamConnectionConfig(portal.url("/").toString(), "viewer", "demo")

            val result = runCatching { container.saveXtreamConnectionConfig(config) }

            assertEquals(1, portal.requestCount)
            assertTrue(result.exceptionOrNull() is XtreamConnectionException)
            assertNull(container.xtreamConnectionConfigRepository.config.value)
        }
    }

    @Test
    fun connectionRejectsRedirectsAndServerFailuresUntilTheSamePortalConfirmsTheAccount() = runTest {
        MockWebServer().use { portal ->
            portal.start()
            val container = AppContainer(context)
            val config = XtreamConnectionConfig(portal.url("/").toString(), "viewer", "demo")
            val original = config.copy(baseUrl = "https://previous.example.org")
            container.xtreamConnectionConfigRepository.save(original)

            val invalid = runCatching {
                container.saveXtreamConnectionConfig(config.copy(baseUrl = portal.url("/?token=invalid").toString()))
            }.exceptionOrNull()
            assertEquals("Renseigne une URL de serveur HTTP ou HTTPS valide.", (invalid as XtreamConnectionException).message)
            assertEquals(0, portal.requestCount)

            suspend fun rejected(response: MockResponse, expected: String) {
                portal.enqueue(response)
                val failure = runCatching { container.saveXtreamConnectionConfig(config) }.exceptionOrNull()
                assertEquals(expected, (failure as XtreamConnectionException).message)
                assertEquals(original, AppContainer(context).xtreamConnectionConfigRepository.config.value)
            }
            MockWebServer().use { other ->
                other.start()
                other.enqueue(MockResponse.Builder().body("""{"user_info":{"auth":1}}""").build())
                rejected(
                    MockResponse.Builder().code(302).addHeader("Location", other.url("/")).build(),
                    "Le serveur a demandé une redirection non autorisée.",
                )
                assertEquals(0, other.requestCount)
            }
            rejected(
                MockResponse.Builder().code(403).body("<html>Forbidden</html>").build(),
                "Serveur indisponible (HTTP 403). Réessaie plus tard.",
            )
            rejected(
                MockResponse.Builder().code(512).build(),
                "Serveur indisponible (HTTP 512). Réessaie plus tard.",
            )
            portal.enqueue(MockResponse.Builder().body("""{"user_info":{"auth":1,"status":"Active"}}""").build())
            container.saveXtreamConnectionConfig(config)
            assertEquals(config.normalized(), AppContainer(context).xtreamConnectionConfigRepository.config.value)
        }
    }

    @Test
    fun legacyAccountKeepsItsLibraryAcrossPasswordChangesAndAccountSwitches() = runTest {
        val original = XtreamConnectionConfig("https://iptv.example.com", "Mike", "1234")
        context.getSharedPreferences("popcorn_xtream_config", Context.MODE_PRIVATE).edit()
            .putString("base_url", original.baseUrl)
            .putString("username", original.username)
            .putString("password", original.password)
            .commit()
        val client = accountClient { 1 }
        val container = AppContainer(context, httpClient = client)
        requireNotNull(container.services.value).userLibraryRepository.toggleFavorite(LibraryItemKind.Live, "42")

        val updated = original.copy(password = "5678")
        container.saveXtreamConnectionConfig(updated)
        assertEquals(setOf("42"), requireNotNull(container.services.value).userLibraryRepository.favorites(LibraryItemKind.Live).first())

        val other = original.copy(username = "Alex")
        container.saveXtreamConnectionConfig(other)
        assertEquals(emptySet<String>(), requireNotNull(container.services.value).userLibraryRepository.favorites(LibraryItemKind.Live).first())

        container.saveXtreamConnectionConfig(original.copy(baseUrl = "https://other.example.com"))
        assertEquals(emptySet<String>(), requireNotNull(container.services.value).userLibraryRepository.favorites(LibraryItemKind.Live).first())

        val restarted = AppContainer(context, httpClient = client)
        restarted.saveXtreamConnectionConfig(updated)
        assertEquals(setOf("42"), requireNotNull(restarted.services.value).userLibraryRepository.favorites(LibraryItemKind.Live).first())
    }

    @Test
    fun originalHistoryCanReopenAfterCreatingAndSwitchingToANamedProfile() = runTest {
        val client = accountClient { 1 }
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(XtreamConnectionConfig("https://iptv.example.com", "LocalHistory", "1234"))
        val original = requireNotNull(container.services.value).userLibraryRepository
        original.toggleFavorite(LibraryItemKind.Live, "42")
        original.recordLastLiveChannel(42)
        original.recordProgress(LibraryItemKind.Movies, "19", null, "Film", null, "mp4", 60_000, 600_000)
        original.setEpisodeWatched("7", "18", true)

        val services = requireNotNull(AppContainer(context, httpClient = client).services.value)
        val account = services.loadProfiles()
        assertEquals(LibraryOwner.Legacy, account.owner)
        assertTrue(account.profiles.isEmpty())
        val created = account.create("Lou", ProfileTheme.COSMOS)
        val id = requireNotNull(created.selectedId)
        val edited = created.edit(id, "Lou-Anne", ProfileTheme.NEON)
        assertTrue(edited.hasLegacyHistory)
        services.profilePreferences.save(services.accountKey, edited)

        val restarted = requireNotNull(AppContainer(context, httpClient = client).services.value)
        val named = restarted.loadProfiles()
        assertEquals(LibraryOwner.Named(id), named.owner)
        val lou = restarted.library(requireNotNull(named.owner))
        assertTrue(lou.favorites(LibraryItemKind.Live).first().isEmpty())
        assertNull(lou.lastPlayback(LibraryItemKind.Live).first())
        assertTrue(lou.progress(LibraryItemKind.Movies).first().isEmpty())
        assertTrue(lou.watchedEpisodeIds().first().isEmpty())
        lou.toggleFavorite(LibraryItemKind.Live, "43")
        restarted.profilePreferences.save(restarted.accountKey, named.copy(selectedId = null))

        val restored = requireNotNull(AppContainer(context, httpClient = client).services.value)
        val profiles = restored.loadProfiles()
        assertEquals(LibraryOwner.Legacy, profiles.owner)
        assertEquals(listOf(ViewerProfile(id, "Lou-Anne", ProfileTheme.NEON)), profiles.profiles)
        val history = restored.library(requireNotNull(profiles.owner))
        assertEquals(setOf("42"), history.favorites(LibraryItemKind.Live).first())
        assertEquals("42", history.lastPlayback(LibraryItemKind.Live).first())
        assertEquals(60_000L, history.progressById(LibraryItemKind.Movies).first().getValue("19").positionMillis)
        assertEquals(setOf("18"), history.watchedEpisodeIds().first())
        assertEquals(setOf("43"), restored.library(LibraryOwner.Named(id)).favorites(LibraryItemKind.Live).first())
    }

    @Test
    fun profileChoiceAndClaimedHistorySurviveRecreatingTheContainer() = runTest {
        val client = accountClient { 1 }
        val container = AppContainer(context, httpClient = client)
        val config = XtreamConnectionConfig("https://iptv.example.com", "ProfileAccount", "1234")
        container.saveXtreamConnectionConfig(config)
        val services = requireNotNull(container.services.value)
        services.userLibraryRepository.toggleFavorite(LibraryItemKind.Live, "42")
        assertEquals(true, services.hasPendingLegacy())
        assertEquals(LegacyClaimResult.Claimed, services.claimLegacy(ProfileId.Chloe))
        val chloe = LibraryOwner.Named(ProfileId.Chloe)
        assertEquals(false, container.profilePreferences.usesPopcornCategories(services.accountKey, chloe))
        container.profilePreferences.setPopcornCategories(services.accountKey, chloe, true)
        // Simulate the previous release, which stored only the last selected ID.
        context.getSharedPreferences("popcorn_profiles", Context.MODE_PRIVATE).edit()
            .putString("last_profile.${services.accountKey}", "chloe")
            .commit()

        val restarted = AppContainer(context, httpClient = client)
        val restored = requireNotNull(restarted.services.value)
        val profiles = restored.loadProfiles()
        assertEquals(ViewerProfile("chloe", "Chloé", ProfileTheme.NEON), profiles.selected)
        assertEquals(true, restarted.profilePreferences.usesPopcornCategories(restored.accountKey, chloe))
        assertEquals(false, restarted.profilePreferences.usesPopcornCategories(restored.accountKey, LibraryOwner.Named(ProfileId.Florian)))
        assertEquals(false, restored.hasPendingLegacy())
        assertEquals(
            setOf("42"),
            restored.library(LibraryOwner.Named(ProfileId.Chloe)).favorites(LibraryItemKind.Live).first(),
        )
        assertEquals(
            emptySet<String>(),
            restored.library(LibraryOwner.Named(ProfileId.Florian)).favorites(LibraryItemKind.Live).first(),
        )
        restarted.saveXtreamConnectionConfig(config.copy(username = "OtherProfileAccount"))
        val other = requireNotNull(restarted.services.value)
        assertEquals(false, restarted.profilePreferences.usesPopcornCategories(other.accountKey, chloe))
        assertEquals(AccountProfiles(emptyList(), null), other.loadProfiles())
        assertEquals(
            emptySet<String>(),
            other.library(LibraryOwner.Named(ProfileId.Chloe)).favorites(LibraryItemKind.Live).first(),
        )
    }

    @Test
    fun splitWithoutSavedSelectionRetainsOriginalOwnersAfterRenameAndAddition() = runTest {
        val client = accountClient { 1 }
        val container = AppContainer(context, httpClient = client)
        val config = XtreamConnectionConfig("https://iptv.example.com", "SplitAccount", "1234")
        container.saveXtreamConnectionConfig(config)
        val services = requireNotNull(container.services.value)
        services.userLibraryRepository.recordProgress(
            LibraryItemKind.Movies, "19", null, "Film", null, "mp4", 60_000, 600_000,
        )
        assertEquals(LegacyClaimResult.Claimed, services.splitLegacy(services.previewLegacySplit()))
        val original = services.loadProfiles()
        assertEquals(
            AccountProfiles(
                listOf(ViewerProfile("chloe", "Chloé", ProfileTheme.NEON), ViewerProfile("florian", "Florian", ProfileTheme.PREMIERE)),
                null,
            ),
            original,
        )
        val renamed = original.edit("chloe", "Alice", ProfileTheme.COSMOS)
        val updated = renamed.create("Chloé", ProfileTheme.WESTERN)
        val newId = requireNotNull(updated.selectedId)
        services.library(LibraryOwner.Named(newId)).recordLastLiveChannel(42)
        container.profilePreferences.save(services.accountKey, updated)

        val restarted = AppContainer(context, httpClient = client)
        restarted.saveXtreamConnectionConfig(config.copy(password = "5678"))
        val restored = requireNotNull(restarted.services.value)
        assertEquals(updated, restored.loadProfiles())
        val alice = restored.library(LibraryOwner.Named("chloe"))
        val chloe = restored.library(LibraryOwner.Named(newId))
        assertEquals(60_000L, alice.progressById(LibraryItemKind.Movies).first().getValue("19").positionMillis)
        assertNull(alice.lastPlayback(LibraryItemKind.Live).first())
        assertEquals("42", chloe.lastPlayback(LibraryItemKind.Live).first())
        assertTrue(chloe.progress(LibraryItemKind.Movies).first().isEmpty())
    }

    @Test
    fun renamingOneOfTwoViewersWithTheSameNameKeepsTheirLibrariesSeparate() = runTest {
        val client = accountClient { 1 }
        val container = AppContainer(context, httpClient = client)
        container.saveXtreamConnectionConfig(XtreamConnectionConfig("https://iptv.example.com", "Household", "1234"))
        val services = requireNotNull(container.services.value)
        val account = services.loadProfiles()
        assertEquals(AccountProfiles(emptyList(), null), account)

        val first = account.create("Lou", ProfileTheme.PREMIERE)
        val firstId = requireNotNull(first.selectedId)
        services.library(LibraryOwner.Named(firstId)).toggleFavorite(LibraryItemKind.Live, "42")
        val both = first.create("Lou", ProfileTheme.NEON)
        val secondId = requireNotNull(both.selectedId)
        services.library(LibraryOwner.Named(secondId)).setEpisodeWatched("7", "18", true)
        container.profilePreferences.save(services.accountKey, both.edit(firstId, "Lou-Anne", ProfileTheme.GIVRE))

        val restarted = AppContainer(context, httpClient = client)
        val restored = requireNotNull(restarted.services.value)
        val profiles = restored.loadProfiles()
        assertEquals(
            AccountProfiles(
                listOf(ViewerProfile(firstId, "Lou-Anne", ProfileTheme.GIVRE), ViewerProfile(secondId, "Lou", ProfileTheme.NEON)),
                firstId,
            ),
            profiles,
        )
        val louAnne = restored.library(LibraryOwner.Named(firstId))
        val lou = restored.library(LibraryOwner.Named(secondId))
        assertEquals(setOf("42"), louAnne.favorites(LibraryItemKind.Live).first())
        assertEquals(emptySet<String>(), louAnne.watchedEpisodeIds().first())
        assertEquals(emptySet<String>(), lou.favorites(LibraryItemKind.Live).first())
        assertEquals(setOf("18"), lou.watchedEpisodeIds().first())
    }

    private fun accountClient(authFor: (password: String?) -> Int): OkHttpClient =
        createDirectHttpClient().newBuilder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("/player_api.php", request.url.encodedPath)
            val auth = authFor(request.url.queryParameter("password"))
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"user_info":{"auth":"$auth","status":"Active"}}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
}
