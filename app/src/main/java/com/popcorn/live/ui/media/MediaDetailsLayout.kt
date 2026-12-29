package com.popcorn.live.ui.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import com.popcorn.live.ui.components.CinemaGold
import com.popcorn.live.ui.components.PopcornBrand
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

internal val MediaGold = Color(0xFFFFD16E)

@Composable
internal fun DetailHeader(
    category: String,
    onBack: () -> Unit,
    modifier: Modifier,
) {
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
internal fun DetailTitle(title: String, metadata: String, compact: Boolean = false) {
    val size = when {
        title.length > 42 -> 38
        compact || title.length > 23 -> 50
        else -> 66
    }
    Text(
        title, color = TextPrimary, style = MaterialTheme.typography.displayLarge,
        fontSize = size.sp, lineHeight = (size + 4).sp, letterSpacing = (-1.4).sp,
        maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
    )
    if (metadata.isNotBlank()) {
        Text(
            metadata, color = CinemaGold, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun MediaBackdrop(backdropUrl: String?, posterUrl: String?) {
    var failedBackdrop by remember(backdropUrl) { mutableStateOf(false) }
    var portrait by remember(backdropUrl) { mutableStateOf(false) }
    var failedPoster by remember(posterUrl) { mutableStateOf(false) }
    val useBackdrop = !failedBackdrop && !backdropUrl.isNullOrBlank()
    val url = if (useBackdrop) backdropUrl else posterUrl?.takeUnless { failedPoster || it == backdropUrl }
    val wide = useBackdrop && !portrait
    val context = LocalContext.current
    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(listOf(Color(0xFF090B11), Color(0xFF1E283C))),
        ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (!url.isNullOrBlank()) key(url) {
            val image = remember(context) {
                ImageRequest.Builder(context).data(url).size(if (useBackdrop) 1280 else 480, 720).scale(Scale.FIT).build()
            }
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
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xF6090C13), .3f to Color(0xD3090C13),
                    .55f to Color(0x87090C13), .78f to Color.Transparent,
                ),
            ).background(
                Brush.verticalGradient(
                    0f to Color(0x88050812), .24f to Color.Transparent,
                    .5f to Color(0x1C090B10), .8f to Color(0xCE090B10), 1f to Color(0xFF090B10),
                ),
            ),
        )
    }
}

@Composable
internal fun MediaProgressLine(progress: PlaybackProgress, modifier: Modifier = Modifier) {
    if (progress.durationMillis <= 0L) return
    val fraction = (progress.positionMillis.toFloat() / progress.durationMillis).coerceIn(0f, 1f)
    Box(modifier.height(4.dp).background(Color.White.copy(alpha = .3f), CircleShape)) {
        Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(MediaGold, CircleShape))
    }
}

@Composable
internal fun MediaResumeTime(progress: PlaybackProgress) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        MovieProgressLine(progress, Modifier.width(200.dp))
        Text(
            if (progress.durationMillis > progress.positionMillis) {
                "${movieTimeLabel(progress.positionMillis)} sur ${movieTimeLabel(progress.durationMillis)}"
            } else "Reprise à ${movieTimeLabel(progress.positionMillis)}",
            color = TextPrimary,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

private data class SynopsisLine(
    val text: String,
    val credit: String? = null,
    val gap: Int = 0,
    val divider: Boolean = false,
)

@Composable
internal fun MediaSynopsis(
    title: String,
    plot: String?,
    onClose: () -> Unit,
    director: String? = null,
    cast: String? = null,
) {
    val back = remember { FocusRequester() }
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val titleStyle = MaterialTheme.typography.displayLarge.copy(
        fontSize = if (title.length > 50) 36.sp else 48.sp,
        lineHeight = if (title.length > 50) 41.sp else 54.sp,
    )
    val body = MaterialTheme.typography.bodyLarge.copy(fontSize = 23.sp, lineHeight = 33.sp)
    val nameStyle = body.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    val labelStyle = nameStyle.copy(fontWeight = FontWeight.Normal)
    var first by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { back.requestFocus() }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(0f to Obsidian, .33f to Obsidian.copy(.94f),
                .57f to Obsidian.copy(.77f), .82f to Color.Transparent),
        ).padding(horizontal = 63.dp, vertical = 36.dp),
    ) {
        val width = minOf(540.dp, maxWidth * .85f)
        val labelWidth = with(density) { 155.sp.toDp().coerceAtMost(width * .42f) }
        val step = with(density) { body.lineHeight.roundToPx() }
        val gap = with(density) { 16.sp.roundToPx() }
        // Wrap once with the same fonts and widths as the rendered lines. D-pad moves
        // can then stop at line boundaries even inside a long list of names.
        val lines = remember(measure, plot, director, cast, width, labelWidth, body, nameStyle) {
            buildList {
                fun wrap(value: String, credit: String? = null, divider: Boolean = false) {
                    val column = if (credit == null) width else width - labelWidth
                    val result = measure.measure(
                        value, style = if (credit == null) body else nameStyle,
                        constraints = Constraints(maxWidth = with(density) { column.roundToPx() }),
                    )
                    for (i in 0 until result.lineCount) {
                        val prefix = if (i == 0) credit else credit?.let { "" }
                        val space = when {
                            i > 0 || isEmpty() -> 0
                            divider -> 2 * gap
                            else -> gap
                        }
                        add(SynopsisLine(value.substring(result.getLineStart(i), result.getLineEnd(i, true)),
                            prefix, space, divider && i == 0))
                    }
                }
                val summary = plot?.trim()?.takeIf(String::isNotEmpty) ?: "Aucun résumé disponible."
                summary.lineSequence().map(String::trim).filter(String::isNotEmpty).forEach { wrap(it) }
                val directorName = director?.trim()?.takeIf(String::isNotEmpty)
                if (directorName != null) wrap(directorName, "Réalisation", divider = true)
                cast?.trim()?.takeIf(String::isNotEmpty)?.let { wrap(it, "Distribution", divider = directorName == null) }
            }
        }
        val titleWidth = maxWidth * .76f
        val titleHeight = measure.measure(
            title, style = titleStyle, maxLines = 3, overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = with(density) { titleWidth.roundToPx() }),
        ).size.height
        // Keep the fixed header, section label and their gaps outside the reading area.
        val headerHeight = with(density) { 50.dp.roundToPx() + 2 * 26.dp.roundToPx() + 22.dp.roundToPx() }
        val available = constraints.maxHeight - titleHeight - headerHeight
        val contentHeight = lines.size * step + lines.sumOf { it.gap }
        val scrollable = contentHeight > available
        val viewport = if (scrollable) available - with(density) { 46.dp.roundToPx() } else available
        val last = remember(lines, viewport, step) {
            var top = lines.lastIndex
            var height = step
            while (top > 0 && height + lines[top].gap + step <= viewport) {
                height += lines[top].gap + step
                top--
            }
            top
        }
        val start = first.coerceAtMost(last)
        var end = start + 1
        var filled = step
        while (end < lines.size && filled + lines[end].gap + step <= viewport) {
            filled += lines[end].gap + step
            end++
        }
        val move = (end - start - 1).coerceIn(1, 4)
        Column(Modifier.fillMaxSize().onPreviewKeyEvent {
            if (it.key != Key.DirectionDown && it.key != Key.DirectionUp) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) {
                first = (first.coerceAtMost(last) + if (it.key == Key.DirectionDown) move else -move).coerceIn(0, last)
            }
            true
        }) {
            Row(Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                MovieAction("Retour", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClose, Modifier.focusRequester(back))
                PopcornBrand(Modifier.width(118.dp).height(50.dp))
            }
            Spacer(Modifier.height(26.dp))
            Text("SYNOPSIS", Modifier.height(26.dp), color = TextSecondary, style = MaterialTheme.typography.titleMedium,
                letterSpacing = 3.sp)
            Text(title, Modifier.width(titleWidth), style = titleStyle, color = TextPrimary,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(22.dp))
            Row(Modifier.weight(1f)) {
                Column(Modifier.width(width)) {
                    for (index in start until end) {
                        val line = lines[index]
                        if (index > start && line.gap > 0) {
                            Box(Modifier.fillMaxWidth().height(with(density) { line.gap.toDp() }), Alignment.Center) {
                                if (line.divider) Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(.22f)))
                            }
                        }
                        Row(Modifier.fillMaxWidth().height(with(density) { step.toDp() }),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (line.credit != null) {
                                Text(line.credit, Modifier.width(labelWidth), style = labelStyle, color = TextSecondary,
                                    maxLines = 1, softWrap = false)
                            }
                            Text(line.text, style = if (line.credit == null) body else nameStyle, color = TextPrimary,
                                maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (scrollable) {
                    Spacer(Modifier.width(24.dp))
                    Canvas(Modifier.width(3.dp).fillMaxHeight()) {
                        val thumb = size.height * viewport / contentHeight
                        val y = if (last == 0) 0f else (size.height - thumb) * start / last
                        drawLine(Color.White.copy(.25f), Offset.Zero, Offset(0f, size.height), size.width, StrokeCap.Round)
                        drawLine(CinemaFocus, Offset(0f, y), Offset(0f, y + thumb), size.width, StrokeCap.Round)
                    }
                }
            }
            if (scrollable) {
                Row(Modifier.height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.width(16.dp).height(26.dp)) {
                        fun arrow(y: Float, armY: Float) {
                            val tip = Offset(center.x, y)
                            drawLine(TextPrimary, Offset(0f, armY), tip, 2.dp.toPx(), StrokeCap.Round)
                            drawLine(TextPrimary, Offset(size.width, armY), tip, 2.dp.toPx(), StrokeCap.Round)
                        }
                        if (start > 0) arrow(0f, center.y * .67f)
                        if (start < last) arrow(size.height, center.y * 1.33f)
                    }
                    Text("Faire défiler", Modifier.padding(start = 11.dp), color = TextSecondary,
                        style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}
