package com.popcorn.live.ui.home

import androidx.test.platform.app.InstrumentationRegistry
import coil3.ColorImage
import coil3.Image
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import org.junit.rules.ExternalResource

/** Keep Compose tests offline even when the dashboard requires real-looking artwork URLs. */
@OptIn(DelicateCoilApi::class)
internal class HomeTestImages : ExternalResource() {
    private lateinit var loader: ImageLoader
    var artwork: (String?) -> Image = { ColorImage(0xFF225588.toInt(), 16, 9) }
    var fail: suspend (String) -> Boolean = { false }

    override fun before() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        loader = ImageLoader.Builder(context).interceptorCoroutineContext(Dispatchers.Main.immediate).components {
            add(object : Interceptor {
                override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                    val url = chain.request.data as? String
                    if (url != null && fail(url)) return ErrorResult(null, chain.request, IOException("Unavailable test image"))
                    return SuccessResult(artwork(url), chain.request, DataSource.MEMORY)
                }
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
    }

    override fun after() {
        SingletonImageLoader.reset()
        loader.shutdown()
    }
}
