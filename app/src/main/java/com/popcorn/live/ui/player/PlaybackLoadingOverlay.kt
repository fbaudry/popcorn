package com.popcorn.live.ui.player

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.BitmapImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Scale
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.Obsidian
import kotlinx.coroutines.delay

private const val LOADING_INDICATOR_DELAY_MILLIS = 650L

@Composable
internal fun PlaybackLoadingOverlay(content: PlayerContent, live: LiveChannelControls?, lineOnly: Boolean) {
    var visible by remember(content.key) { mutableStateOf(false) }
    LaunchedEffect(content.key) {
        delay(LOADING_INDICATOR_DELAY_MILLIS)
        visible = true
    }
    if (!visible) return

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!lineOnly) {
            val programme = live?.currentProgram
            val backdrop = programme?.backdropUrl ?: content.backdropUrl
            val context = LocalContext.current.applicationContext
            // Never compete with the stream for a new panorama or retain a previous channel's art.
            val panorama by key(content.key, backdrop) {
                produceState<ImageBitmap?>(null) {
                    if (backdrop.isNullOrBlank()) return@produceState
                    val request = ImageRequest.Builder(context).data(backdrop).size(1280, 720)
                        .scale(Scale.FIT).networkCachePolicy(CachePolicy.DISABLED).build()
                    val result = context.imageLoader.execute(request) as? SuccessResult
                    val bitmap = (result?.image as? BitmapImage)?.bitmap
                    value = bitmap?.takeIf { it.width > it.height }?.asImageBitmap()
                }
            }
            val title = if (live == null) content.loadingTitle else {
                programme?.title?.takeIf(String::isNotBlank) ?: catalogDisplayTitle(content.title)
            }
            val label = if (live == null) content.loadingLabel else "En direct"
            Box(Modifier.matchParentSize().background(Obsidian)) {
                val image = panorama
                if (image != null) {
                    Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Spacer(Modifier.matchParentSize().background(Brush.verticalGradient(
                        0f to Color(0x7705080D), .38f to Color(0xB805080D),
                        .58f to Color(0xB805080D), 1f to Color(0x8805080D),
                    )))
                } else {
                    Spacer(Modifier.matchParentSize().background(Brush.radialGradient(listOf(Color(0xFF3C211B), Obsidian))))
                }
            }
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxHeight(.52f).fillMaxWidth(.86f),
                verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (live != null && panorama == null) {
                    val channel = catalogDisplayTitle(content.title)
                    val url = content.imageUrl?.trim()?.takeIf(String::isNotBlank)
                    val logo = if (url == null) null else key(url) {
                        // Match the request made by ChannelCard so Coil can reuse the same logo.
                        val request = remember(context) {
                            ImageRequest.Builder(context).data(url).size(256, 144).scale(Scale.FIT).build()
                        }
                        rememberAsyncImagePainter(request).state.collectAsState().value as? AsyncImagePainter.State.Success
                    }
                    Box(Modifier.height(88.dp), contentAlignment = Alignment.Center) {
                        if (logo != null) {
                            Image(logo.painter, null, Modifier.size(184.dp, 88.dp), contentScale = ContentScale.Fit)
                        } else if (title != channel) {
                            Text(channel, color = CinemaFocus, style = MaterialTheme.typography.headlineMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (live != null) Spacer(Modifier.size(11.dp).background(LiveRed, CircleShape))
                    Text(
                        label.uppercase(), color = CinemaFocus, style = MaterialTheme.typography.titleLarge,
                        fontSize = 18.sp, letterSpacing = 3.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(20.dp))
                val titleSize = when {
                    title.length < 17 -> 63
                    title.length < 32 -> 56
                    else -> 43
                }
                Text(
                    title, color = CinemaFocus, style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.SemiBold, fontSize = titleSize.sp, lineHeight = (titleSize + 4).sp,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.fillMaxHeight(.2f).fillMaxWidth(.23f)) {
            HorizonLine(Modifier.align(Alignment.BottomCenter).offset(y = 20.dp).fillMaxWidth().height(40.dp))
        }
    }
}

@Composable
private fun HorizonLine(modifier: Modifier) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val travel = if (reduced) null else rememberInfiniteTransition(label = "Horizon").animateFloat(
        initialValue = .095f,
        targetValue = .905f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_200, easing = CubicBezierEasing(.42f, 0f, .58f, 1f)),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "Lueur",
    )
    Spacer(modifier.drawWithCache {
        val rail = Brush.horizontalGradient(
            0f to Color.Transparent, .14f to Color(0x87FFF4D8), .86f to Color(0x87FFF4D8), 1f to Color.Transparent,
        )
        val radius = size.width * .145f
        val amber = Color(0xFFFFCF89)
        val streak = Brush.horizontalGradient(
            listOf(Color.Transparent, amber, Color.White, amber, Color.Transparent),
            startX = -radius, endX = radius,
        )
        val halo = Brush.radialGradient(
            listOf(Color(0xDDFFB971), Color.Transparent), center = Offset.Zero, radius = radius,
        )
        val stroke = 1.5.dp.toPx()
        onDrawBehind {
            drawLine(rail, Offset(0f, center.y), Offset(size.width, center.y), stroke)
            translate(size.width * (travel?.value ?: .5f), center.y) {
                scale(1f, .22f, pivot = Offset.Zero) { drawCircle(halo, radius, Offset.Zero) }
                drawLine(streak, Offset(-radius, 0f), Offset(radius, 0f), stroke)
            }
        }
    })
}
