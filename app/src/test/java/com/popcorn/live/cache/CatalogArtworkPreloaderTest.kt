package com.popcorn.live.cache

import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.imageDecoderEnabled
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
class CatalogArtworkPreloaderTest {
    @Test
    fun preloadedArtworkIsReusedByAnOrdinaryImageRequestWithoutNetwork() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val context = RuntimeEnvironment.getApplication()
        val cache = DiskCache.Builder()
            .directory(context.cacheDir.resolve("artwork-preload-test"))
            .build()
        val requests = AtomicInteger()
        val png = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4z8AAAAMBAQDJ/pLvAAAAAElFTkSuQmCC",
        )
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests.incrementAndGet()
            val now = System.currentTimeMillis()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .sentRequestAtMillis(now)
                .receivedResponseAtMillis(now)
                .header("Cache-Control", "public, max-age=3600")
                .body(png.toResponseBody("image/png".toMediaType()))
                .build()
        }.build()
        val loader = ImageLoader.Builder(context)
            .diskCache(cache)
            // Use the Fire OS 6 bitmap decoder instead of Robolectric's ImageDecoder shadow.
            .imageDecoderEnabled(false)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }, cacheStrategy = { CacheControlCacheStrategy() }))
            }
            .build()
        try {
            val url = "http://cdn.example.com/poster.png"

            CatalogArtworkPreloader(context, loader).preload(listOf(url, url))
            val result = loader.execute(
                ImageRequest.Builder(context)
                    .data(url)
                    .networkCachePolicy(CachePolicy.DISABLED)
                    .build(),
            )

            assertTrue(result.toString(), result is SuccessResult)
            assertEquals(DataSource.DISK, (result as SuccessResult).dataSource)
            assertEquals(1, requests.get())
        } finally {
            loader.shutdown()
            Dispatchers.resetMain()
        }
    }
}
