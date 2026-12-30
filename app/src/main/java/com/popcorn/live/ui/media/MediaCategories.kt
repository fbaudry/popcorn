package com.popcorn.live.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.home.Copy
import com.popcorn.live.ui.home.Honey
import com.popcorn.live.ui.home.LocalCategoryDirectory
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.onboarding.CategoryChoice
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

/** One remote cursor. The lazy list never has to focus a row that is not mounted yet. */
@Composable
internal fun MediaCategories(
    initial: MediaKind,
    menu: String,
    onDismiss: () -> Unit,
    onSelected: (CategoryChoice) -> Unit,
) {
    // Keep an open directory stable if a refresh finishes while the viewer is browsing.
    val source = LocalCategoryDirectory.current
    val sections = remember { source.sections }
    val kinds = remember { sections.keys.toList() }
    if (kinds.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val density = LocalDensity.current
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        // Dialog creates its own window. Retain the same 1280 × 720 TV canvas as Home.
        CompositionLocalProvider(LocalDensity provides density) {
            CategoryPanel(initial, menu, sections, kinds, onSelected)
        }
    }
}

internal fun categoryWindow(index: Int, count: Int, visible: Int): Int =
    (index - visible / 2).coerceIn(0, (count - visible).coerceAtLeast(0))

@Composable
private fun CategoryPanel(
    initial: MediaKind,
    menu: String,
    sections: Map<MediaKind, List<CategoryChoice>>,
    kinds: List<MediaKind>,
    onSelected: (CategoryChoice) -> Unit,
) {
    var tab by remember { mutableIntStateOf(kinds.indexOf(initial).coerceAtLeast(0)) }
    val kind = kinds[tab]
    val choices = sections.getValue(kind)
    val active = CatalogMenuIds.categoryId(menu).takeIf { kind == initial }
    var index by remember(kind) {
        mutableIntStateOf(choices.indexOfFirst { it.category.id == active }.coerceAtLeast(0))
    }
    var tabs by remember { mutableStateOf(false) }
    val cursor = remember { FocusRequester() }
    val list = rememberLazyListState(index)
    val slide = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        cursor.requestFocus()
        slide.animateTo(1f, tween(240))
    }
    LaunchedEffect(kind, index) {
        val info = list.layoutInfo
        val rowHeight = info.visibleItemsInfo.firstOrNull()?.size ?: 1
        val visible = (info.viewportSize.height / rowHeight.coerceAtLeast(1)).coerceAtLeast(1)
        val top = categoryWindow(index, choices.size, visible)
        if (kotlin.math.abs(list.firstVisibleItemIndex - top) > 6) list.scrollToItem(top)
        else list.animateScrollToItem(top)
    }
    val current = choices[index]
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent)))) {
        Column(
            Modifier.width(540.dp).fillMaxHeight().graphicsLayer {
                translationX = (slide.value - 1f) * 72.dp.toPx()
                alpha = slide.value
            }.background(Color(0xFF10131E)).padding(horizontal = 38.dp, vertical = 32.dp)
                .focusRequester(cursor).onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionUp -> if (index == 0) tabs = true else if (!tabs) index--
                        Key.DirectionDown -> if (tabs) tabs = false else if (index < choices.lastIndex) index++
                        Key.DirectionLeft -> if (tabs) tab = (tab - 1).coerceAtLeast(0) else tabs = true
                        Key.DirectionRight -> if (tabs) tab = (tab + 1).coerceAtMost(kinds.lastIndex) else onSelected(current)
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (tabs) tabs = false else onSelected(current)
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }.focusable(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Copy("Toutes les catégories", 32)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                kinds.forEachIndexed { i, format ->
                    val focused = tabs && tab == i
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .background(if (focused) Honey else Color.White.copy(if (tab == i) .15f else .05f))
                            .clickable { tab = i; tabs = false }.semantics { selected = i == tab },
                        contentAlignment = Alignment.Center,
                    ) {
                        Copy(if (format == MediaKind.Movies) "Films" else "Séries", 20,
                            color = if (focused) FocusText else if (tab == i) Honey else TextSecondary)
                    }
                }
            }
            LazyColumn(Modifier.weight(1f), state = list) {
                items(choices.size, key = { choices[it].category.id }) { row ->
                    val item = choices[row]
                    val focused = row == index && !tabs
                    val checked = item.category.id == active
                    Row(
                        Modifier.fillMaxWidth().height(54.dp)
                            .background(if (focused) Honey else Color.Transparent)
                            .clickable { onSelected(item) }.semantics { selected = focused }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Copy(item.label, 20, Modifier.weight(1f), if (focused) FocusText else TextPrimary)
                        if (checked) Copy("✓", 20, color = if (focused) FocusText else Honey)
                    }
                }
            }
            Copy(current.category.name.ifBlank { current.label }, 17, color = TextSecondary, lines = 2)
            Copy("${index + 1} / ${choices.size}       ←  Format       OK  Ouvrir       Retour", 16, color = Honey)
        }
    }
}
