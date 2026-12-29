package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import com.popcorn.live.ui.components.CatalogSearchHeader
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.components.CinemaGold
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.launch

internal val detailsEase = CubicBezierEasing(.19f, .83f, .3f, 1f)
private val groupEase = CubicBezierEasing(.15f, .83f, .26f, 1f)
private val zoomEase = CubicBezierEasing(.16f, .78f, .28f, 1f)

@Composable
internal fun DetailHeader(category: String, onBack: () -> Unit, modifier: Modifier) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PopcornBrand(Modifier.width(153.dp).height(48.dp))
        Spacer(Modifier.width(16.dp))
        Spacer(Modifier.width(1.dp).height(23.dp).background(Color.White.copy(.35f)))
        Text(
            category, Modifier.weight(1f).padding(horizontal = 16.dp), color = CinemaGold,
            style = MaterialTheme.typography.titleLarge, letterSpacing = 1.5.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        MovieAction("Retour", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onBack, modifier)
    }
}

@Composable
internal fun MediaBackdrop(backdropUrl: String?, posterUrl: String?, animate: Boolean = false) {
    var failedBackdrop by remember(backdropUrl) { mutableStateOf(false) }
    var portrait by remember(backdropUrl) { mutableStateOf(false) }
    var failedPoster by remember(posterUrl) { mutableStateOf(false) }
    val useBackdrop = !failedBackdrop && !backdropUrl.isNullOrBlank()
    val url = if (useBackdrop) backdropUrl else posterUrl?.takeUnless { failedPoster || it == backdropUrl }
    val wide = useBackdrop && !portrait
    val context = LocalContext.current
    val zoom = remember { Animatable(1f) }
    LaunchedEffect(animate) {
        if (animate) zoom.animateTo(1.045f, tween(1450, easing = zoomEase))
    }
    Box(
        Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF090B11), Color(0xFF1E283C)))),
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (!url.isNullOrBlank()) key(url) {
            val image = remember(context) {
                ImageRequest.Builder(context).data(url).size(if (useBackdrop) 1280 else 480, 720).scale(Scale.FIT).build()
            }
            Box(Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(.7f, .4f)
                scaleX = zoom.value
                scaleY = scaleX
            }, contentAlignment = Alignment.CenterEnd) {
                AsyncImage(
                    model = image, contentDescription = null,
                    contentScale = if (wide) ContentScale.Crop else ContentScale.Fit,
                    alignment = if (wide) Alignment.TopCenter else Alignment.Center,
                    onSuccess = {
                        val art = it.result.image
                        if (wide && art.height > art.width) portrait = true
                    },
                    onError = { if (useBackdrop) failedBackdrop = true else failedPoster = true },
                    modifier = if (wide) Modifier.fillMaxSize()
                        else Modifier.padding(end = 58.dp).fillMaxWidth(.36f).fillMaxHeight(.86f),
                )
            }
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xF7090C13), .3f to Color(0xC2090C13),
                    .53f to Color(0x66090C13), .74f to Color.Transparent,
                ),
            ).background(
                Brush.verticalGradient(0f to Color(0x85050812), .23f to Color.Transparent),
            ).background(
                Brush.verticalGradient(
                    0f to Color.Transparent, .33f to Color(0x22090B10),
                    .72f to Color(0xE8090B10), .93f to Color(0xFF090B10),
                ),
            ),
        )
    }
}

@Composable
private fun Modifier.detailEntry(order: Int): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(415, delayMillis = order * 55, easing = groupEase))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 21.76.dp.toPx()
    }
}

@Composable
internal fun DetailSurface(
    kind: CatalogSearchKind,
    title: String,
    metadata: String,
    story: String?,
    backdropUrl: String?,
    posterUrl: String?,
    play: FocusRequester,
    down: FocusRequester?,
    actions: @Composable RowScope.(search: FocusRequester) -> Unit,
    collection: @Composable () -> Unit,
) {
    val search = LocalCatalogSearch.current
    val lens = remember { FocusRequester() }
    val showSearch = {
        val scoped = search?.openScoped
        if (scoped != null) scoped(kind, CatalogMenuIds.ALL, kind.title) else search?.open?.invoke()
        Unit
    }
    Box(Modifier.fillMaxSize().catalogSearchShortcut(search != null, showSearch)) {
        MediaBackdrop(backdropUrl, posterUrl, animate = true)
        CatalogSearchHeader()
        if (search != null) {
            var focused by remember { mutableStateOf(false) }
            BackHandler(enabled = focused) { play.requestFocus() }
            Row(
                Modifier.align(Alignment.TopEnd).padding(top = 35.dp, end = 222.dp).height(46.dp)
                    .focusRequester(lens).focusProperties {
                        up = play
                        left = play
                        right = play
                        this.down = play
                    }.onFocusChanged { focused = it.isFocused }
                    .background(if (focused) CinemaGold else Color(0xB0111119))
                    .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = showSearch)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (focused) Color(0xFF281807) else TextPrimary
                Icon(Icons.Rounded.Search, null, Modifier.size(23.dp), tint = ink)
                Text("Rechercher", color = ink, fontSize = 19.sp)
            }
        }
        Column(Modifier.padding(start = 56.dp, top = 116.dp).width(730.dp).height(216.dp).detailEntry(0)) {
            val size = when {
                title.length > 25 -> 37
                title.length > 19 -> 47
                else -> 65
            }
            Box(Modifier.fillMaxWidth().height(73.dp), contentAlignment = Alignment.CenterStart) {
                Text(title, color = TextPrimary, fontSize = size.sp, lineHeight = size.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = (-.045).em, maxLines = if (size == 37) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.padding(top = 7.dp).height(26.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val movie = kind == CatalogSearchKind.Movies
                Canvas(Modifier.size(21.dp)) {
                    val unit = this.size.width / 24f
                    val top = if (movie) 5f else 7f
                    drawRoundRect(TextPrimary, Offset(2 * unit, top * unit), Size(20 * unit, 14 * unit),
                        CornerRadius(2 * unit), style = Stroke(1.8f * unit))
                    if (movie) {
                        drawLine(TextPrimary, Offset(3 * unit, 10 * unit), Offset(21 * unit, 10 * unit), 1.8f * unit)
                        for (x in 4..16 step 6) {
                            drawLine(TextPrimary, Offset(x * unit, 5 * unit), Offset((x + 4) * unit, 10 * unit), 1.8f * unit)
                        }
                    } else drawLine(TextPrimary, Offset(5 * unit, 3 * unit), Offset(19 * unit, 3 * unit), 1.8f * unit)
                }
                Text(if (movie) "FILM" else "SÉRIE", color = TextPrimary, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                if (metadata.isNotBlank()) {
                    Text("•   $metadata", color = Color(0xFFE3E7ED), fontSize = 19.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            DetailStory(story)
        }
        Row(
            Modifier.padding(start = 56.dp, top = 339.dp, end = 56.dp).fillMaxWidth().height(58.dp)
                .detailEntry(1).focusProperties {
                    up = FocusRequester.Cancel
                    this.down = down ?: FocusRequester.Cancel
                },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) { actions(if (search == null) FocusRequester.Cancel else lens) }
        Box(Modifier.padding(top = 424.dp).fillMaxWidth().detailEntry(2)) { collection() }
    }
}

@Composable
private fun DetailStory(story: String?) {
    val fade = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(story) }
    LaunchedEffect(story) {
        if (previous != story) {
            previous = story
            fade.snapTo(.4f)
            fade.animateTo(1f, tween(190))
        }
    }
    if (!story.isNullOrBlank()) {
        Text(story, Modifier.padding(top = 14.dp).width(604.dp).graphicsLayer { alpha = fade.value },
            color = Color(0xFFE5E8EF), fontSize = 20.sp, lineHeight = 27.5.sp, maxLines = 3,
            overflow = TextOverflow.Ellipsis)
    }
}

internal fun remainingLabel(progress: PlaybackProgress): String {
    val remaining = progress.durationMillis - progress.positionMillis
    if (remaining <= 0L) return "À ${movieTimeLabel(progress.positionMillis)}"
    val minutes = ((remaining + 30_000L) / 60_000L).coerceAtLeast(1)
    return "$minutes min restante${if (minutes == 1L) "" else "s"}"
}

@Composable
internal fun MovieAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = label,
    primary: Boolean = false,
    progress: PlaybackProgress? = null,
    compact: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val zoom = animateFloatAsState(if (focused) 1.026f else 1f, tween(320, easing = detailsEase), label = "detailAction")
    val ink = if (focused || primary) Color(0xFF0A1018) else TextPrimary
    val surface = when {
        focused -> Color(0xFFFBFCFF)
        primary -> Color(0xFFD9E0EA)
        else -> Color(0xF0262B35)
    }
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier.height(57.dp).onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onClick)
            .semantics { contentDescription = description }
            .graphicsLayer { scaleX = zoom.value; scaleY = scaleX }
            .background(surface, shape)
            .then(if (focused) Modifier.border(2.dp, Color(0xFFF0F5FF), shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = if (compact) 14.dp else if (primary) 24.dp else 21.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
        ) {
            Icon(icon, null, Modifier.size(if (primary) 21.dp else 25.dp), tint = ink)
            Text(label, color = ink, fontSize = if (compact) 19.sp else 21.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = (-.024).em, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (progress != null && !compact) {
                Spacer(Modifier.width(1.dp).height(22.dp).background(Color(0xFF87909B)))
                Text(remainingLabel(progress), color = Color(0xFF3B424D), fontSize = 17.sp, maxLines = 1)
            }
        }
        if (progress != null && progress.durationMillis > 0) {
            Box(Modifier.matchParentSize().padding(horizontal = 20.dp, vertical = 3.dp), Alignment.BottomStart) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x2E162030))) {
                    Box(Modifier.fillMaxWidth((progress.positionMillis.toFloat() / progress.durationMillis).coerceIn(0f, 1f))
                        .height(3.dp).background(Color(0xFF273747)))
                }
            }
        }
    }
}

@Composable
internal fun MediaSynopsis(
    title: String,
    plot: String?,
    onClose: () -> Unit,
    director: String? = null,
    cast: String? = null,
    metadata: String? = null,
) {
    val back = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val slide = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        back.requestFocus()
        launch { fade.animateTo(1f, tween(200)) }
        slide.animateTo(1f, tween(280, easing = detailsEase))
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(
            Brush.horizontalGradient(0f to Color(0x3D06090D), 1f to Color(0xBD070A10)),
        ).padding(end = 49.dp, top = 48.dp, bottom = 48.dp).onPreviewKeyEvent {
            if (it.key != Key.DirectionDown && it.key != Key.DirectionUp) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) {
                val distance = scroll.viewportSize * .7f
                scroll.dispatchRawDelta(if (it.key == Key.DirectionDown) distance else -distance)
            }
            true
        },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            Modifier.width(550.dp).heightIn(min = 448.dp).graphicsLayer {
                translationX = size.width * .06f * (1f - slide.value)
            }.background(Color(0xFC161C26), RoundedCornerShape(19.dp)).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, color = TextPrimary, fontSize = 31.sp, lineHeight = 34.sp,
                fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(plot?.takeIf(String::isNotBlank) ?: "Aucun résumé disponible.", color = TextPrimary,
                    fontSize = 19.sp, lineHeight = 25.sp)
                listOf("Réalisation" to director, "Distribution" to cast, "Informations" to metadata).forEach { (label, text) ->
                    if (!text.isNullOrBlank()) Text("$label   $text", color = TextSecondary, fontSize = 19.sp, lineHeight = 25.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MovieAction("Fermer", Icons.Rounded.Close, onClose, Modifier.focusRequester(back).focusProperties {
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                })
                if (scroll.maxValue > 0) Text("↑ ↓  Faire défiler", color = TextSecondary, fontSize = 17.sp)
            }
        }
    }
}
