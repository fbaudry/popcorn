package com.popcorn.live.di

import android.content.Context
import com.popcorn.live.cache.LegacyClaimResult
import com.popcorn.live.config.XtreamConnectionConfig
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId
import com.popcorn.live.xtream.XtreamConnectionException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.net.Proxy

@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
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

        val restarted = AppContainer(context, httpClient = client)
        restarted.saveXtreamConnectionConfig(updated)
        assertEquals(setOf("42"), requireNotNull(restarted.services.value).userLibraryRepository.favorites(LibraryItemKind.Live).first())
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
        container.profilePreferences.saveLastProfile(services.accountKey, ProfileId.Chloe)

        val restarted = AppContainer(context, httpClient = client)
        val restored = requireNotNull(restarted.services.value)
        assertEquals(ProfileId.Chloe, restarted.profilePreferences.lastProfile(restored.accountKey))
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
        assertNull(restarted.profilePreferences.lastProfile(other.accountKey))
        assertEquals(
            emptySet<String>(),
            other.library(LibraryOwner.Named(ProfileId.Chloe)).favorites(LibraryItemKind.Live).first(),
        )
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
