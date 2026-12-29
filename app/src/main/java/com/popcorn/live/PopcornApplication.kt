package com.popcorn.live

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.popcorn.live.cache.ArtworkDiskCache
import com.popcorn.live.di.AppContainer

class PopcornApplication : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(OkHttpNetworkFetcherFactory(cacheStrategy = { CacheControlCacheStrategy() }))
        }
        .diskCache {
            // Coil 3 would clear a directory with Coil 2's journal version.
            val cache = DiskCache.Builder().directory(context.cacheDir.resolve("coil3_disk_cache")).build()
            ArtworkDiskCache(cache, context.cacheDir.resolve("image_cache"))
        }
        .build()
}
