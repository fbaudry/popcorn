package com.popcorn.live.cache

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.fetch.SourceResult
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.Options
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
                            .decoderFactory(DiskOnlyDecoder)
                            .build(),
                    )
                }
                delay(100L)
            }
        } catch (_: IOException) {
            // Artwork preloading is optional when app cache storage is unavailable.
        }
    }

    // Coil has already written the HTTP response to disk before calling the decoder.
    private object DiskOnlyDecoder : Decoder.Factory {
        override fun create(
            result: SourceResult,
            options: Options,
            imageLoader: ImageLoader,
        ) = Decoder { DecodeResult(ColorDrawable(Color.TRANSPARENT), isSampled = false) }
    }
}
