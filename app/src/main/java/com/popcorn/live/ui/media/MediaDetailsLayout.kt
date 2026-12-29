package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import com.popcorn.live.ui.components.CatalogSearchHeader
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.components.LocalCatalogSearch
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.components.catalogSearchShortcut
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun DetailHeader(category: String, onBack: () -> Unit, modifier: Modifier) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PopcornBrand(Modifier.width(153.dp).height(48.dp))
        Spacer(Modifier.width(16.dp))
        Spacer(Modifier.width(1.dp).height(23.dp).background(OutlineGhost))
        Text(
            category, Modifier.weight(1f).padding(horizontal = 16.dp), color = Accent,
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
    Box(
        Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Obsidian, SurfaceHighest))),
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (!url.isNullOrBlank()) key(url) {
            val image = remember(context) {
                ImageRequest.Builder(context).data(url).size(if (useBackdrop) 1280 else 480, 720).scale(Scale.FIT).build()
            }
            val opacity = cinemaArtworkOpacity(animate)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }, contentAlignment = Alignment.CenterEnd) {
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
                    0f to Obsidian.copy(.97f), .38f to Obsidian.copy(.86f),
                    .62f to Obsidian.copy(.62f), .86f to Color.Transparent,
                ),
            ).background(
                Brush.verticalGradient(
                    0f to Obsidian.copy(.84f), .24f to Color.Transparent,
                    .52f to Obsidian.copy(.58f), .82f to Obsidian.copy(.94f), 1f to Obsidian,
                ),
            ),
        )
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
    // Keep the focus targets in the first composition, before the screen requests focus.
    Box(Modifier.fillMaxSize().catalogSearchShortcut(search != null, showSearch), contentAlignment = Alignment.Center) {
        MediaBackdrop(backdropUrl, posterUrl, animate = true)
        val collectionHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() * .35f }
        Column(Modifier.fillMaxSize(.9f)) {
            CatalogSearchHeader {
                if (search != null) {
                    var focused by remember { mutableStateOf(false) }
                    BackHandler(enabled = focused) { play.requestFocus() }
                    MovieAction("Rechercher", Icons.Rounded.Search, showSearch,
                        Modifier.focusRequester(lens).focusProperties {
                            up = play
                            left = play
                            right = play
                            this.down = play
                        }.onFocusChanged { focused = it.isFocused },
                        compact = true,
                    )
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth(.65f), verticalArrangement = Arrangement.Center) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.displayLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 7.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val movie = kind == CatalogSearchKind.Movies
                    Canvas(Modifier.size(18.dp)) {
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
                    Text(if (movie) "FILM" else "SÉRIE", color = TextPrimary, style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    if (metadata.isNotBlank()) {
                        Text("•   $metadata", color = TextPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!story.isNullOrBlank()) {
                    Text(story, Modifier.padding(top = 8.dp), color = TextPrimary,
                        style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).focusProperties {
                    up = FocusRequester.Cancel
                    this.down = down ?: FocusRequester.Cancel
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { actions(if (search == null) FocusRequester.Cancel else lens) }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().heightIn(min = collectionHeight)) { collection() }
        }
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
    val ink = if (primary) FocusText else TextPrimary
    val surface = when {
        primary -> Accent
        focused -> SurfaceHighest
        else -> SurfaceHigh
    }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, interactionSource = null, indication = null, onClick = onClick)
            .semantics { contentDescription = description }
            .then(if (focused) Modifier.border(2.dp, Accent, RoundedCornerShape(12.dp)) else Modifier)
            .padding(4.dp).heightIn(min = 40.dp).background(surface, shape),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(icon, null, Modifier.size(19.dp), tint = ink)
            Text(label, color = ink, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (progress != null && !compact) {
                Spacer(Modifier.width(1.dp).height(22.dp).background(ink.copy(.4f)))
                Text(remainingLabel(progress), color = ink, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        }
        if (progress != null && progress.durationMillis > 0) {
            Box(Modifier.matchParentSize().padding(horizontal = 14.dp, vertical = 3.dp), Alignment.BottomStart) {
                Box(Modifier.fillMaxWidth().height(5.dp).background(if (primary) FocusText else OutlineGhost).padding(1.dp)) {
                    Box(Modifier.fillMaxWidth((progress.positionMillis.toFloat() / progress.durationMillis).coerceIn(0f, 1f))
                        .height(3.dp).background(Accent))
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
    LaunchedEffect(Unit) { back.requestFocus() }
    Box(
        Modifier.fillMaxSize().background(Obsidian.copy(.7f)).onPreviewKeyEvent {
            if (it.key != Key.DirectionDown && it.key != Key.DirectionUp) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) {
                val distance = scroll.viewportSize * .7f
                scroll.dispatchRawDelta(if (it.key == Key.DirectionDown) distance else -distance)
            }
            true
        },
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize(.9f), horizontalArrangement = Arrangement.End) {
            Column(
                Modifier.fillMaxWidth(.55f).fillMaxHeight()
                    .background(SurfaceLow, RoundedCornerShape(16.dp)).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.displaySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(plot?.takeIf(String::isNotBlank) ?: "Aucun résumé disponible.", color = TextPrimary,
                        style = MaterialTheme.typography.bodyLarge)
                    listOf("Réalisation" to director, "Distribution" to cast, "Informations" to metadata).forEach { (label, text) ->
                        if (!text.isNullOrBlank()) Text("$label   $text", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MovieAction("Fermer", Icons.Rounded.Close, onClose, Modifier.focusRequester(back).focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    })
                    if (scroll.maxValue > 0) Text("↑ ↓  Faire défiler", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
