package com.popcorn.live.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.rememberConstraintsSizeResolver
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import com.popcorn.live.ui.home.Copy
import com.popcorn.live.ui.home.Gold
import com.popcorn.live.ui.home.TileBase
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import kotlin.math.roundToInt

// Shared, small palettes avoid pixel readback from hardware bitmaps on TV.
private val backings = listOf(
    Brush.linearGradient(listOf(Color(0xFF204251), Color(0xFF102333), Color(0xFF101929))),
    Brush.linearGradient(listOf(Color(0xFF723B3A), Color(0xFF3A1924), Color(0xFF301722))),
    Brush.linearGradient(listOf(Color(0xFF434368), Color(0xFF292742), Color(0xFF151929))),
    Brush.linearGradient(listOf(Color(0xFF285153), Color(0xFF132D32), Color(0xFF101D27))),
)
private val emptyBacking = Brush.verticalGradient(
    .22f to TileBase, .71f to Color(0xFF0D101C), .98f to Color(0xFF070911),
)
private val sideShade = Brush.horizontalGradient(
    0f to Color(0xED070B17), .39f to Color(0xB8070B17), .77f to Color.Transparent,
)
private val bottomShade = Brush.verticalGradient(
    .28f to Color.Transparent, .72f to Color(0xCE070B17), 1f to Color(0xFA070B17),
)

internal enum class TileFormat { Shelf, Gallery, Wide, Compact, Hero }

internal fun posterWidth(width: Int, height: Int, aspect: Float): Int =
    (height * aspect).roundToInt().coerceIn(0, (width * .40f).roundToInt())

/**
 * The parent keeps focus, gestures and progress. One request uses the fixed outer bounds,
 * never the poster slot. Learning the aspect ratio cannot resize or restart that request.
 */
@Composable
internal fun MediaTile(
    image: String?,
    title: String,
    caption: String,
    format: TileFormat,
    modifier: Modifier = Modifier,
    drift: State<Float>? = null,
    labelMotion: Modifier = Modifier,
    titleColor: Color = TextPrimary,
    captionColor: Color? = null,
    agreement: String? = null,
    onFailure: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val resolver = rememberConstraintsSizeResolver()
    val url = image?.trim()?.takeIf(String::isNotEmpty)
    var failed by remember(url) { mutableStateOf(false) }
    val painter = if (url == null) null else key(url) {
        val request = remember(context, resolver) {
            ImageRequest.Builder(context).data(url).size(resolver)
                .scale(Scale.FIT).precision(Precision.INEXACT).build()
        }
        rememberAsyncImagePainter(
            model = request, contentScale = ContentScale.Fit,
            onError = {
                failed = true
                onFailure?.invoke(url)
            },
        )
    }
    val source = painter?.intrinsicSize ?: Size.Unspecified
    // Reserve the usual 2:3 slot during loading so text stays in place on a cache miss.
    val aspect = when {
        painter == null || failed -> 0f
        source.isSpecified && source.width > 0 && source.height > 0 -> source.width / source.height
        else -> 2f / 3f
    }
    val landscape = aspect > 1f
    val compact = format == TileFormat.Compact
    val stacked = compact || format == TileFormat.Hero
    val large = format == TileFormat.Wide || format == TileFormat.Hero
    val titleSize = when {
        compact -> 17
        large -> 25
        landscape || agreement != null -> 20
        format == TileFormat.Gallery -> 23
        else -> 21
    }
    val tone = title.hashCode().mod(backings.size)
    val secondary = when {
        landscape -> Color(0xFFEEE2D5)
        tone == 1 -> Color(0xFFF8D3C3)
        else -> Color(0xFFCFDFEB)
    }

    Layout(
        modifier = modifier.fillMaxSize().then(resolver).clipToBounds()
            .background(if (aspect == 0f) emptyBacking else backings[tone]),
        content = {
            Box {
                if (painter != null) {
                    val motion = if (!landscape || drift == null) Modifier else Modifier.graphicsLayer {
                        scaleX = drift.value
                        scaleY = scaleX
                    }
                    Image(painter, null, Modifier.fillMaxSize().then(motion),
                        contentScale = if (landscape) ContentScale.Crop else ContentScale.Inside)
                    if (landscape) Box(Modifier.fillMaxSize().background(if (stacked) bottomShade else sideShade))
                }
            }
            Column(
                labelMotion.padding(horizontal = if (compact) 9.dp else 14.dp, vertical = if (compact) 7.dp else 9.dp),
                horizontalAlignment = if (stacked && !landscape) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(if (compact || agreement != null) 4.dp else 8.dp),
            ) {
                if (agreement != null) Copy(agreement, 14,
                    Modifier.background(Gold).padding(horizontal = 6.dp, vertical = 3.dp), FocusText)
                val lines = if (compact || agreement != null) 2 else 3
                // Both posters in a row keep the same height when one title wraps.
                if (compact && !landscape) {
                    Box(Modifier.heightIn(min = 38.dp), contentAlignment = Alignment.Center) {
                        Copy(title, titleSize, lines = lines, color = titleColor, weight = FontWeight.Bold,
                            textAlign = TextAlign.Center)
                    }
                } else {
                    Copy(title, titleSize, lines = lines, color = titleColor, weight = FontWeight.Bold,
                        textAlign = if (stacked && !landscape) TextAlign.Center else TextAlign.Start)
                }
                if (caption.isNotBlank()) {
                    val size = when {
                        compact -> 14
                        large -> 17
                        else -> 15
                    }
                    Copy(caption, size, color = captionColor ?: secondary, weight = FontWeight.Medium)
                }
            }
        },
    ) { children, bounds ->
        val width = bounds.maxWidth
        val height = bounds.maxHeight
        val side = !stacked && aspect > 0f && !landscape
        val strip = if (side) posterWidth(width, height, aspect) else 0
        val labelWidth = if (landscape && !stacked) (width * .64f).roundToInt() else width - strip
        val label = children[1].measure(Constraints.fixedWidth(labelWidth).copy(maxHeight = height))
        val below = stacked && !landscape && aspect > 0f
        val art = children[0].measure(Constraints.fixed(
            if (side) strip else width, if (below) height - label.height else height,
        ))
        layout(width, height) {
            art.place(0, 0)
            label.place(strip, if (stacked && aspect > 0f) height - label.height else (height - label.height) / 2)
        }
    }
}
