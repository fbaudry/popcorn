package com.popcorn.live.ui.live

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.scale
import com.popcorn.live.xtream.XtreamNormalizer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class ChannelMotif { Tricolor, Circles, Diagonal, Chevron, Light }

internal data class ChannelPalette(
    val light: Color,
    val tone: Color,
    val motif: ChannelMotif = ChannelMotif.Light,
)

internal val Graphite = ChannelPalette(Color(0xFF576070), Color(0xFF252931))

internal fun monogramPalette(identity: String): ChannelPalette =
    channelPalette(((identity.hashCode() and Int.MAX_VALUE) % 360).toFloat())

private fun channelPalette(hue: Float): ChannelPalette {
    val light = Color.hsv(hue, saturation = .68f, value = .62f)
    return ChannelPalette(light, lerp(Graphite.tone, light, .35f))
}

// Compare the whole station name. TF1 Séries Films must not inherit TF1's artwork.
internal fun stationIdentity(name: String): String =
    XtreamNormalizer.cleanChannelName(name, removeVideoQuality = true).uppercase().replace(" ", "")

internal fun stationPalette(identity: String): ChannelPalette? = when (identity) {
    "TF1", "TF1+1" -> ChannelPalette(Color(0xFF345DCD), Color(0xFFBE3555), ChannelMotif.Tricolor)
    "FRANCE2" -> ChannelPalette(Color(0xFFB23257), Color(0xFF59162C), ChannelMotif.Circles)
    "FRANCE3" -> ChannelPalette(Color(0xFF1161AF), Color(0xFF103C65), ChannelMotif.Circles)
    "FRANCE4" -> ChannelPalette(Color(0xFF792599), Color(0xFF3A204D), ChannelMotif.Circles)
    "FRANCE5" -> ChannelPalette(Color(0xFF107B62), Color(0xFF183C38), ChannelMotif.Circles)
    "ARTE" -> ChannelPalette(Color(0xFFAD4920), Color(0xFF4D2016), ChannelMotif.Diagonal)
    "M6" -> ChannelPalette(Color(0xFF657588), Color(0xFF222B37), ChannelMotif.Chevron)
    "W9" -> ChannelPalette(Color(0xFF9464BC), Color(0xFF34184D))
    "TFX" -> ChannelPalette(Color(0xFFB34727), Color(0xFF66251C), ChannelMotif.Diagonal)
    "TMC" -> ChannelPalette(Color(0xFF4E5973), Color(0xFF222637))
    "L'ÉQUIPE", "L’ÉQUIPE" -> ChannelPalette(Color(0xFFA03243), Color(0xFF3A1D2B))
    else -> null
}

internal val LocalChannelLogoColors = staticCompositionLocalOf { ChannelLogoColors() }

internal class ChannelLogoColors(
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) {
    // The catalog session shares only colors across screens. Coil owns the images.
    private val palettes = LruCache<String, ChannelPalette>(128)

    operator fun get(url: String): ChannelPalette? = palettes.get(url)

    suspend fun extract(url: String, bitmap: Bitmap): ChannelPalette = withContext(dispatcher) {
        palettes.get(url) ?: run {
            val pixels = IntArray(32 * 32)
            bitmap.scale(32, 32).getPixels(pixels, 0, 32, 0, 0, 32, 32)
            logoPalette(pixels).also { palettes.put(url, it) }
        }
    }
}

private fun logoPalette(pixels: IntArray): ChannelPalette {
    val hues = IntArray(24)
    val hsl = FloatArray(3)
    var visible = 0
    var dark = 0
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        visible++
        val red = pixel shr 16 and 255
        val green = pixel shr 8 and 255
        val blue = pixel and 255
        val peak = maxOf(red, green, blue)
        if (peak < 90) dark++
        if (peak < 55 || peak - minOf(red, green, blue) < 36) continue
        ColorUtils.RGBToHSL(red, green, blue, hsl)
        // Round to the nearest 15°, keeping the reds around 0° and 360° together.
        hues[((hsl[0] + 7.5f) / 15f).toInt() % hues.size]++
    }
    val dominant = hues.indices.maxBy { hues[it] }
    if (hues[dominant] < maxOf(2, visible / 50)) {
        // Keep a dark monochrome mark readable without recoloring its pixels.
        return if (dark * 2 > visible) Graphite.copy(light = Color(0xFFB6BEC9)) else Graphite
    }
    return channelPalette(dominant * 15f)
}
