package com.popcorn.live.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.ui.live.channelLogoUrls
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.xtream.XtreamNormalizer

@Composable
fun ChannelLogo(
    name: String,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    contentPadding: Dp = 5.dp,
    framed: Boolean = true,
    fallbackStyle: TextStyle? = null,
    contentScale: ContentScale = ContentScale.Fit,
    sources: List<LiveChannelVariant> = emptyList(),
) {
    val urls = remember(imageUrl, sources) { channelLogoUrls(imageUrl, sources) }
    var logoIndex by remember(urls) { mutableIntStateOf(0) }
    val url = urls.getOrNull(logoIndex)
    val shape = RoundedCornerShape(cornerRadius)
    val backgroundColor = if (framed) Accent.copy(alpha = 0.14f) else Color.Transparent
    val borderColor = if (framed) Accent.copy(alpha = 0.32f) else Color.Transparent

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(width = 1.dp, color = borderColor, shape = shape),
    ) {
        if (url == null) {
            ChannelMonogram(name, style = fallbackStyle)
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = contentScale,
                loading = {
                    ChannelMonogram(name, style = fallbackStyle)
                },
                error = {
                    if (logoIndex < urls.lastIndex) LaunchedEffect(url) { logoIndex++ }
                    ChannelMonogram(name, style = fallbackStyle)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
            )
        }
    }
}

private val logoParts = Regex("""[\p{L}\p{M}]+|\p{N}+|\+""")

internal fun channelMonogram(name: String): String {
    val station = XtreamNormalizer.cleanChannelName(catalogDisplayTitle(name), removeVideoQuality = true)
    val parts = logoParts.findAll(station.uppercase()).map { it.value }.toList()
    val compact = parts.joinToString("")
    if (compact.none(Char::isLetterOrDigit)) return "TV"
    if (compact.length <= 4 || (compact.length == 5 && '+' in compact)) return compact
    if (parts.size == 1) return compact.take(3)
    // Keep numbers and time shifts distinct, including on numbered sports feeds.
    val initials = parts.joinToString("") { if (it.first().isLetter()) it.take(1) else it }
    return if (initials.length <= 4) initials else initials.take(2) + initials.takeLast(2)
}

@Composable
internal fun ChannelMonogram(name: String, modifier: Modifier = Modifier, style: TextStyle? = null) {
    val letters = remember(name) { channelMonogram(name) }
    val shape = RoundedCornerShape(34, 10, 34, 10)
    Box(
        modifier.fillMaxWidth(.9f).fillMaxHeight(.72f).wrapContentSize()
            .aspectRatio(1f + .34f * (letters.length - 1), matchHeightConstraintsFirst = true)
            .background(CinemaFocus, shape),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = letters,
            modifier = Modifier.padding(horizontal = 3.dp),
            style = (style ?: MaterialTheme.typography.displaySmall).copy(
                color = Obsidian, fontWeight = FontWeight.Bold,
                lineHeight = 1.em, letterSpacing = (-.035f).em,
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 42.sp),
            maxLines = 1,
        )
    }
}
