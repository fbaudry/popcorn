package com.popcorn.live.ui.media

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.ui.components.cinemaTileFocus
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

@Composable
internal fun DetailRailHeading(
    title: String,
    count: String,
    content: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = TextPrimary, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        Box(Modifier.weight(1f)) { content() }
        Text(count, color = TextSecondary, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
    }
}

internal fun detailCount(index: Int, total: Int, unit: String): String =
    if (index >= 0) "${(index + 1).toString().padStart(2, '0')} / ${total.toString().padStart(2, '0')}"
    else "$total $unit${if (total == 1) "" else "s"}"

/** Keep only the four full covers and their neighbours composed, even for long seasons. */
@Composable
internal fun DetailRail(
    count: Int,
    initial: Int,
    focus: FocusRequester,
    up: FocusRequester,
    down: FocusRequester = FocusRequester.Cancel,
    modifier: Modifier = Modifier,
    onSelection: (index: Int, focused: Boolean) -> Unit,
    onOpen: (Int) -> Unit,
    content: @Composable (index: Int, focused: Boolean, click: () -> Unit) -> Unit,
) {
    if (count == 0) return
    var index by remember { mutableIntStateOf(initial.coerceIn(0, count - 1)) }
    var start by remember { mutableIntStateOf((index - 3).coerceAtLeast(0)) }
    var active by remember { mutableStateOf(false) }
    val first = start.coerceIn(0, (count - 4).coerceAtLeast(0))
    fun select(next: Int) {
        index = next.coerceIn(0, count - 1)
        start = first.coerceIn((index - 3).coerceAtLeast(0), index)
        onSelection(index, true)
    }
    BoxWithConstraints(
        modifier.fillMaxWidth().clipToBounds().focusRequester(focus).focusProperties {
            this.up = up
            this.down = down
        }.onFocusChanged {
            active = it.isFocused
            onSelection(index.coerceAtMost(count - 1), active)
        }.onPreviewKeyEvent {
            val key = it.key
            val step = when (key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
            val ok = key == Key.Enter || key == Key.DirectionCenter || key == Key.NumPadEnter
            if (step == 0 && !ok) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) {
                if (step != 0) select(index + step)
                else if (it.nativeKeyEvent.repeatCount == 0) onOpen(index.coerceAtMost(count - 1))
            }
            true
        }.focusable(),
    ) {
        val edge = 6.dp
        val gap = 14.dp
        val width = (maxWidth - edge * 2 - gap * 3) / 4
        val height = (width * (9f / 16f)).coerceIn(108.dp, 174.dp)
        Box(Modifier.fillMaxWidth().height(height + edge * 2)) {
            for (i in maxOf(first - 1, 0) until minOf(first + 6, count)) {
                key(i) {
                    // Place the next focused cover in view on the same frame as the key press.
                    val x = edge + (width + gap) * (i - first)
                    Box(Modifier.offset(x, edge).width(width).height(height), propagateMinConstraints = true) {
                        content(i, active && index == i) { select(i); onOpen(i) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailCover(
    title: String,
    subtitle: String?,
    imageUrl: String?,
    active: Boolean,
    onOpen: () -> Unit,
    badge: String? = null,
    progress: PlaybackProgress? = null,
) {
    Box(
        Modifier.fillMaxSize().semantics(mergeDescendants = true) {
            role = Role.Button
            focused = active
            onClick { onOpen(); true }
        }.cinemaTileFocus(active, inset = 0.dp).clipToBounds()
            .background(SurfaceHigh),
    ) {
        if (!imageUrl.isNullOrBlank()) {
            val drift = if (reducedCinemaMotion()) null else animateFloatAsState(
                if (active) PopcornMotion.ARTWORK_FOCUS_SCALE else 1f,
                tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing), label = "detailArt",
            )
            AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = drift?.value ?: 1f
                scaleY = scaleX
            })
        }
        Box(Modifier.matchParentSize().background(
            Brush.verticalGradient(.2f to Obsidian.copy(.08f), .65f to Obsidian.copy(.82f), 1f to Obsidian),
        ))
        if (badge != null) {
            Text(badge, Modifier.align(Alignment.TopEnd).padding(6.dp).background(Obsidian.copy(.87f))
                .padding(horizontal = 8.dp, vertical = 3.dp), color = TextPrimary, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium,
                maxLines = if (badge == null) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (progress != null) {
            MovieProgressLine(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
        }
    }
}
