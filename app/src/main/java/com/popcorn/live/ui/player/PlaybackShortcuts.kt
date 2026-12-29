package com.popcorn.live.ui.player

import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.cinemaTileFocus
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.flow.distinctUntilChanged

internal const val SHORTCUT_GUIDE_MILLIS = 3_000L

@Composable
internal fun PlayerShortcutGuide(isLive: Boolean, canZap: Boolean) {
    val countdown = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        countdown.animateTo(0f, tween(SHORTCUT_GUIDE_MILLIS.toInt(), easing = LinearEasing))
    }
    Row(
        Modifier.padding(top = 32.dp).background(SurfaceLow.copy(alpha = .96f)).border(1.dp, OutlineGhost)
            .drawWithContent {
                drawContent()
                val y = size.height - 1.4.dp.toPx()
                drawLine(Accent, Offset(size.width * .02f, y),
                    Offset(size.width * (.02f + .96f * countdown.value), y), 2.8.dp.toPx())
            }.padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLive && canZap) {
            Hint("↑", "Chaîne précédente")
            Divider()
            Hint("↓", "Chaîne suivante")
            Divider()
        } else if (!isLive) {
            Hint("OK", "Lecture / pause")
            Divider()
        }
        Hint("←", "Ouvrir le menu", "→")
    }
}

@Composable
private fun Divider() = Spacer(Modifier.width(1.dp).height(38.dp).background(OutlineGhost))

@Composable
private fun Hint(first: String, description: String, second: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOfNotNull(first, second).forEach { key ->
            Box(Modifier.widthIn(min = 38.dp).height(38.dp).background(Accent), contentAlignment = Alignment.Center) {
                Text(key, color = FocusText, fontSize = if (key == "OK") 16.sp else 21.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        Text(description, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun FavoriteStrip(controls: LiveChannelControls) {
    val channels = controls.favorites
    val list = rememberLazyListState()
    var focusedIndex by remember { mutableIntStateOf(-1) }
    val gap = 16.9.dp
    LaunchedEffect(list, channels) {
        if (channels.isNotEmpty()) {
            snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Int } }
                .distinctUntilChanged().collect { ids -> if (ids.isNotEmpty()) controls.onLoadProgrammeWindow(ids) }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Mes favoris", Modifier.weight(1f), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        val count = if (focusedIndex in channels.indices) "${focusedIndex + 1} / ${channels.size}"
            else "${channels.size} chaîne" + if (channels.size == 1) "" else "s"
        Text(count, color = TextSecondary, fontSize = 15.sp)
    }
    if (channels.isEmpty()) {
        Text("Aucune chaîne favorite. Choisis l’étoile pour en ajouter une.", color = TextSecondary, fontSize = 15.sp)
        return
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = (maxWidth - gap * 4) / 5
        LazyRow(Modifier.fillMaxWidth(), state = list, horizontalArrangement = Arrangement.spacedBy(gap)) {
            itemsIndexed(channels, key = { _, item -> item.streamId }) { index, item ->
                var focused by remember { mutableStateOf(false) }
                Box(
                    Modifier.width(width).height(132.dp).padding(vertical = 5.dp)
                        .onFocusChanged {
                            focused = it.isFocused
                            if (focused) focusedIndex = index else if (focusedIndex == index) focusedIndex = -1
                        }
                        .cinemaTileFocus(focused, 0.dp, 1f)
                        .background(SurfaceHigh).clickable { controls.onFavoriteSelected(item.streamId) },
                ) {
                    ChannelLogo(item.title, item.logoUrl, Modifier.align(Alignment.TopCenter).width(92.dp).height(62.dp),
                        framed = false)
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(SurfaceLow).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(catalogDisplayTitle(item.title), color = TextPrimary, fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.programme ?: "En direct", color = TextSecondary, fontSize = 15.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
