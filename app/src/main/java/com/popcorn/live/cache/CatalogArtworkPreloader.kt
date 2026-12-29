package com.popcorn.live.cache

import android.content.Context
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.BlackholeDecoder
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

@OptIn(ExperimentalCoilApi::class)
internal class CatalogArtworkPreloader(
    private val context: Context,
    private val imageLoader: ImageLoader = context.imageLoader,
) {
    private val diskOnly = BlackholeDecoder.Factory()

    suspend fun canBackfill(): Boolean = withContext(Dispatchers.IO) {
        try {
            val cache = imageLoader.diskCache ?: return@withContext false
            cache.size < cache.maxSize * 3 / 4
        } catch (_: IOException) {
            false
        }
    }

    suspend fun preload(urls: Iterable<String?>, prioritize: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            val cache = imageLoader.diskCache ?: return@withContext
            val candidates = urls.asSequence().mapNotNull { it?.trim() }
                .filter { it.toHttpUrlOrNull() != null }
                .distinct()
            for (url in candidates) {
                if (!prioritize && cache.size >= cache.maxSize * 3 / 4) break
                if (cache.openSnapshot(url)?.use { true } == true) continue

                withTimeoutOrNull(6_000L) {
                    imageLoader.execute(
                        ImageRequest.Builder(context)
                            .data(url)
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .decoderFactory(diskOnly)
                            .build(),
                    )
                }
                delay(100L)
            }
        } catch (_: IOException) {
            // Artwork preloading is optional when app cache storage is unavailable.
        }
    }
}
