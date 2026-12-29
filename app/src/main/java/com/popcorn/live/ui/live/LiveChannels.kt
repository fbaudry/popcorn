package com.popcorn.live.ui.live

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Scale
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.ui.components.ChannelMonogram
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.flow.first

internal const val LIVE_COLUMNS = 4

// Up on the first row belongs to the sports shelf or the TV tab.
internal fun liveGridVerticalTarget(index: Int, size: Int, key: Key): Int? = when (key) {
    Key.DirectionUp -> (index - LIVE_COLUMNS).takeIf { it >= 0 }
    Key.DirectionDown -> {
        val last = size - 1
        if (index / LIVE_COLUMNS == last / LIVE_COLUMNS) index else minOf(index + LIVE_COLUMNS, last)
    }
    else -> null
}

internal fun liveGridStart(index: Int, firstVisible: Int, rows: Int, sports: Boolean): Int {
    val header = if (sports) 1 else 0
    val line = index / LIVE_COLUMNS * LIVE_COLUMNS
    return if (line + header < firstVisible) line + header
    else (line - (rows - 1) * LIVE_COLUMNS).coerceAtLeast(0) + header
}

internal fun List<LiveChannel>.liveRowIndex(streamId: Int?, previousIndex: Int): Int {
    if (isEmpty()) return -1
    if (getOrNull(previousIndex)?.streamId == streamId) return previousIndex
    val index = indexOfFirst { it.streamId == streamId }
    return if (index >= 0) index else previousIndex.coerceIn(0, lastIndex)
}

@Composable
internal fun RestoreLiveRow(
    list: LazyListState,
    streamId: Int?,
    index: Int,
    requester: FocusRequester,
    onRestored: () -> Unit,
) {
    LaunchedEffect(streamId, index) {
        if (streamId == null || index < 0) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        if (list.layoutInfo.visibleItemsInfo.none { it.key == streamId }) list.scrollToItem(index)
        snapshotFlow { list.layoutInfo.visibleItemsInfo }.first { rows -> rows.any { it.key == streamId } }
        withFrameNanos { }
        if (requester.requestFocus()) onRestored()
    }
}

internal fun channelLogoUrls(icon: String?, sources: List<LiveChannelVariant>): List<String> =
    (listOf(icon) + sources.map { it.channel.streamIcon })
        .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        .distinct()

@Composable
internal fun ChannelCard(
    channel: LiveChannel,
    sources: List<LiveChannelVariant>,
    guide: LiveProgrammeGuide?,
    now: Long,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    number: Int? = null,
    favorite: Boolean = false,
    logoModifier: Modifier = Modifier,
    onFavoriteToggled: (() -> Unit)? = null,
) {
    val name = remember(channel.name) { catalogDisplayTitle(channel.name) }
    val identity = remember(name) { stationIdentity(name) }
    val reference = remember(identity) { stationPalette(identity) }
    val current = guide?.now(now)?.takeIf { it.title.isNotBlank() }
    val urls = remember(channel.streamIcon, sources) { channelLogoUrls(channel.streamIcon, sources) }
    var logoIndex by remember(urls) { mutableIntStateOf(0) }
    val url = urls.getOrNull(logoIndex)
    val colors = LocalChannelLogoColors.current
    var palette by remember(identity, url, colors) {
        mutableStateOf(reference ?: if (url == null) monogramPalette(identity) else colors[url])
    }
    val logo = if (url == null) null else key(url) {
        val context = LocalContext.current
        val request = remember(context, reference) {
            ImageRequest.Builder(context).data(url).size(256, 144).scale(Scale.FIT)
                .allowHardware(reference != null).build()
        }
        val state by rememberAsyncImagePainter(request).state.collectAsState()
        if (state is AsyncImagePainter.State.Error) LaunchedEffect(Unit) { logoIndex++ }
        state as? AsyncImagePainter.State.Success
    }
    if (palette == null && url != null && logo != null) {
        val bitmap = (logo.result.image as? BitmapImage)?.bitmap
        if (bitmap != null) LaunchedEffect(url, bitmap, colors) { palette = colors.extract(url, bitmap) }
    }
    val background = remember(palette) { Modifier.channelCardBackground(palette ?: Graphite) }
    val shape = RoundedCornerShape(14.dp)
    val frame = RoundedCornerShape(18.dp)
    var focused by remember { mutableStateOf(false) }
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val zoom = animateFloatAsState(
        if (focused) 1.02f else 1f,
        tween(if (reduced) 0 else PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing),
        label = "Channel logo",
    )
    Box(
        modifier.onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                role = Role.Button, interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = "Regarder", onClick = onPlay,
                onLongClickLabel = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                onLongClick = onFavoriteToggled,
            )
            .clearAndSetSemantics {
                contentDescription = buildString {
                    if (number != null) append("$number, ")
                    append(name)
                    if (favorite) append(", favori")
                    append(", ").append(current?.title ?: "En direct")
                }
            }
            .background(if (focused) Obsidian else Color.Transparent, frame)
            .border(2.5.dp, if (focused) CinemaFocus else Color.Transparent, frame)
            .padding(4.dp)
            .clip(shape)
            .then(background)
            .border(1.dp, Color(0x27FFFFFF), shape),
    ) {
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(.60f),
            contentAlignment = Alignment.Center,
        ) {
            // Compensate for transparent margins in the wide logos, keeping the preview anchor fixed.
            val height = when (identity) {
                "TF1", "TF1+1" -> .94f
                "ARTE" -> 1f
                "M6" -> .61f
                else -> .67f
            }
            Box(logoModifier.fillMaxWidth(.48f).fillMaxHeight(height), contentAlignment = Alignment.Center) {
                if (logo != null) {
                    Row(
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoom.value
                            scaleY = zoom.value
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(logo.painter, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Fit)
                        if (identity == "TF1+1") {
                            Text("+1", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                        }
                    }
                }
            }
            if (logo == null) {
                Column(
                    Modifier.fillMaxWidth(.76f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    ChannelMonogram(name, Modifier.fillMaxHeight(.46f).graphicsLayer {
                        scaleX = zoom.value
                        scaleY = zoom.value
                    })
                    Text(
                        name, color = TextPrimary, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (number != null) {
            Text(
                number.toString().padStart(2, '0'), Modifier.padding(start = 12.dp, top = 8.dp),
                color = Color(0xCFFFFFFF), style = MaterialTheme.typography.labelLarge, maxLines = 1,
            )
        }
        if (favorite) {
            Icon(
                Icons.Rounded.Favorite, null,
                Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 9.dp).size(16.dp), tint = LiveRed,
            )
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth(.89f).fillMaxHeight(.60f),
            contentAlignment = Alignment.Center,
        ) {
            if (current != null) {
                Text(
                    current.title, color = TextPrimary, style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.size(8.dp).background(LiveRed, CircleShape))
                    Text("En direct", color = Color(0xFFDAE0E9), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (current != null) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxHeight(.22f), contentAlignment = Alignment.Center) {
                ProgrammeProgress(current.progressAt(now), CinemaFocus, Modifier.fillMaxWidth(.87f))
            }
        }
    }
}

@Composable
internal fun ChannelBanner(
    channel: LiveChannel,
    guide: LiveProgrammeGuide?,
    now: Long,
    status: String?,
    modifier: Modifier = Modifier,
    previewModifier: Modifier = Modifier,
) {
    val name = catalogDisplayTitle(channel.name)
    val current = guide?.now(now)
    val title = current?.title ?: name
    val next = guide?.programmes?.firstOrNull {
        it.startAtMillis > now && (current == null || it.startAtMillis >= current.endAtMillis)
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).padding(end = 18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(9.dp).background(LiveRed, CircleShape))
                Text("En direct", color = TextPrimary, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                if (current != null) {
                    Spacer(Modifier.size(1.dp, 17.dp).background(TextSecondary.copy(alpha = .48f)))
                    Text(
                        name, Modifier.weight(1f, fill = false), color = TextPrimary,
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (status != null) {
                    Text(
                        status, color = TextSecondary, style = MaterialTheme.typography.labelLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                title, color = TextPrimary,
                style = when {
                    title.length > 54 -> MaterialTheme.typography.headlineMedium
                    title.length > 34 -> MaterialTheme.typography.headlineLarge
                    else -> MaterialTheme.typography.displayLarge
                },
                maxLines = if (current != null) 2 else 1, overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (current != null) {
                    Text(programmeClockLabel(current.startAtMillis), color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    ProgrammeProgress(current.progressAt(now), CinemaFocus, Modifier.width(164.dp))
                    Text(programmeClockLabel(current.endAtMillis), color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                } else {
                    Text(
                        if (guide == null || guide.isLoading) "Chargement du programme…" else "Programme indisponible",
                        color = TextSecondary, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    )
                }
                if (next != null) {
                    Spacer(Modifier.size(1.dp, 18.dp).background(TextSecondary.copy(alpha = .48f)))
                    Text("À suivre", color = TextSecondary, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        if (next.startAtMillis == current?.endAtMillis) next.title
                        else "${programmeClockLabel(next.startAtMillis)}  ·  ${next.title}",
                        color = TextPrimary, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // The existing preview player's surface expands into these bounds without moving the grid.
        Spacer(previewModifier.fillMaxHeight().aspectRatio(16f / 9f))
    }
}

@Composable
private fun ProgrammeProgress(progress: Float, color: Color, modifier: Modifier) {
    Box(modifier.height(3.dp).clip(CircleShape).background(color.copy(alpha = .23f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(color, CircleShape))
    }
}
