package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.home.Copy
import com.popcorn.live.ui.home.Gold
import com.popcorn.live.ui.home.Honey
import com.popcorn.live.ui.home.LocalCategoryDirectory
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary

private data class ChoicePanel(
    val page: MovieFilterPage,
    val options: MediaBrowseOptions,
    val choices: List<MovieChoice>,
    val position: Int,
    val topRow: Int,
)

@Composable
internal fun MovieCollectionTools(
    state: MediaUiState,
    section: AppSection,
    resume: Boolean,
    canBrowse: Boolean,
    exact: Boolean,
    focused: Boolean,
    position: Int,
    topRow: Int,
    onOptions: (MediaBrowseOptions) -> Unit,
    onPosition: (Int, Int) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    choose: (String) -> Unit,
    onSectionSelected: (AppSection) -> Unit,
    onLanguageSelected: (String?) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier,
) {
    val directory = LocalCategoryDirectory.current
    val series = section == AppSection.Series
    val controls = remember(state, section, resume, canBrowse, exact) {
        collectionControls(state, series, resume, canBrowse, exact)
    }
    var control by rememberSaveable { mutableStateOf(MovieFilterPage.Order) }
    var panel by remember { mutableStateOf<ChoicePanel?>(null) }
    var cursor by remember { mutableIntStateOf(0) }
    val opened = panel
    val selected = if (opened == null) controls.indexOfFirst { it.page == control }.coerceAtLeast(0) else cursor

    fun preview(menu: ChoicePanel, index: Int) {
        val choice = menu.choices[index]
        cursor = index
        if (menu.page == MovieFilterPage.Letter) {
            state.browseFacets?.letterPositions?.get(choice.value)?.let { onPosition(it, it / COLLECTION_COLUMNS) }
        } else {
            val next = menu.options.preview(menu.page, choice.value) ?: return
            onOptions(next)
            if (next == menu.options) onPosition(menu.position, menu.topRow) else onPosition(0, 0)
        }
    }

    fun close(accept: Boolean, down: Boolean = false) {
        val menu = panel ?: return
        val choice = menu.choices.getOrNull(cursor)
        panel = null
        if (!accept || choice == null) {
            if (menu.page != MovieFilterPage.Letter && choice != null && menu.options.preview(menu.page, choice.value) != null) {
                onOptions(menu.options)
            }
            onPosition(menu.position, menu.topRow)
            return
        }
        when (menu.page) {
            MovieFilterPage.Letter -> {
                val target = state.browseFacets?.letterPositions?.get(choice.value)
                if (target == null) onPosition(menu.position, menu.topRow) else onDown()
            }
            MovieFilterPage.Categories -> choose(choice.value)
            MovieFilterPage.Languages -> { onLanguageSelected(choice.value.ifEmpty { null }); onDown() }
            MovieFilterPage.Sections -> onSectionSelected(AppSection.valueOf(choice.value))
            else -> if (down) onDown()
        }
    }

    fun activate(index: Int) {
        if (opened != null) {
            if (index < 0) return close(false)
            if (index != cursor) preview(opened, index)
            return close(true)
        }
        val page = controls.getOrNull(index)?.page ?: return
        control = page
        when (page) {
            MovieFilterPage.Unseen -> {
                onOptions(state.browseOptions.copy(unseen = !state.browseOptions.unseen))
                onPosition(0, 0)
            }
            MovieFilterPage.Reset -> {
                control = MovieFilterPage.Order
                onOptions(MediaBrowseOptions())
                if (state.selectedLanguage != null) onLanguageSelected(null)
                onPosition(0, 0)
            }
            MovieFilterPage.All -> choose(CatalogMenuIds.ALL)
            MovieFilterPage.List -> choose(CatalogMenuIds.FAVORITES)
            MovieFilterPage.Resume -> choose(CatalogMenuIds.RESUME)
            MovieFilterPage.Switch -> onSectionSelected(if (series) AppSection.Movies else AppSection.Series)
            MovieFilterPage.Refresh -> if (!state.isRefreshing) onRefresh()
            else -> {
                val choices = movieChoices(page, state, position, section, directory)
                if (choices.isEmpty()) return
                cursor = choices.indexOfFirst { it.chosen }.coerceAtLeast(0)
                panel = ChoicePanel(page, state.browseOptions, choices, position, topRow)
            }
        }
    }

    BackHandler(focused && opened != null) { close(false) }
    val scroll = rememberLazyListState()
    val hot = if (opened == null) selected else selected + 1
    val entrance = remember { Animatable(1f) }
    LaunchedEffect(opened?.page) {
        if (!focused) return@LaunchedEffect
        entrance.snapTo(0f)
        entrance.animateTo(1f, tween(208))
    }
    LaunchedEffect(hot, opened?.page, controls.size, focused) {
        if (!focused) return@LaunchedEffect
        val info = scroll.layoutInfo
        val width = info.viewportSize.width
        val itemWidth = info.visibleItemsInfo.firstOrNull { it.index == hot }?.size ?: width / 7
        val offset = -(width - itemWidth).coerceAtLeast(0) / 2
        if (hot == 0) scroll.scrollToItem(0) else scroll.animateScrollToItem(hot, offset)
    }
    LazyRow(
        state = scroll,
        modifier = modifier.height(58.dp).onPreviewKeyEvent { event ->
            val down = event.type == KeyEventType.KeyDown
            when (event.key) {
                Key.DirectionLeft, Key.DirectionRight -> if (down) {
                    val delta = if (event.key == Key.DirectionLeft) -1 else 1
                    if (opened != null) {
                        val index = (cursor + delta).coerceIn(0, opened.choices.lastIndex)
                        if (index != cursor) preview(opened, index)
                    } else {
                        val current = controls.indexOfFirst { it.page == control }.coerceAtLeast(0)
                        control = controls[(current + delta).coerceIn(controls.indices)].page
                    }
                }
                Key.DirectionUp -> if (down) { if (opened != null) close(false) else onUp() }
                Key.DirectionDown -> if (down) { if (opened != null) close(true, down = true) else onDown() }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (!down) activate(selected)
                else -> return@onPreviewKeyEvent false
            }
            true
        }.focusable().graphicsLayer {
            alpha = .42f + .58f * entrance.value
            translationY = 8.32.dp.toPx() * (1f - entrance.value)
        },
        horizontalArrangement = Arrangement.spacedBy(10.624.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 8.192.dp),
    ) {
        if (opened == null) {
            items(controls.size) { i ->
                val tool = controls[i]
                FilterButton(
                    tool.label, tool.chosen, focused && selected == i, expands = tool.page.expands,
                    page = tool.page,
                ) { activate(i) }
            }
        } else {
            item { FilterButton(opened.page.title, false, false, back = true) { activate(-1) } }
            items(opened.choices.size) { i ->
                val choice = opened.choices[i]
                FilterButton(choice.label, choice.chosen, focused && selected == i, choice.count) { activate(i) }
            }
        }
    }
}

@Composable
private fun FilterButton(
    label: String,
    active: Boolean,
    hot: Boolean,
    count: Int? = null,
    expands: Boolean = false,
    back: Boolean = false,
    page: MovieFilterPage? = null,
    action: () -> Unit,
) {
    val color = when {
        hot -> FocusText
        active || back -> Honey
        else -> TextPrimary
    }
    Row(
        Modifier.height(42.75.dp).focusProperties { canFocus = false }
            .semantics { selected = active }
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = action)
            .graphicsLayer { scaleX = if (hot) 1.039f else 1f; scaleY = scaleX }
            .then(when {
                hot -> Modifier.background(Gold)
                active -> Modifier.background(Color(0x1BFBC376)).border(1.dp, Honey)
                back -> Modifier
                else -> Modifier.background(Color(0x0BFFFFFF)).border(1.dp, Color(0x29FFFFFF))
            })
            .padding(horizontal = 15.87.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.7.dp),
    ) {
        FilterGlyph(page, back, active, color)
        Copy(label, 19, Modifier.widthIn(max = 320.dp), color, weight = if (hot) FontWeight.SemiBold else FontWeight.Medium)
        if (count != null) Copy(
            count.toString(), 16, Modifier.background(color.copy(.1f)).padding(horizontal = 6.dp, vertical = 4.dp),
            color.copy(alpha = .84f),
        )
        if (expands) Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(21.dp), tint = color)
    }
}

@Composable
private fun FilterGlyph(page: MovieFilterPage?, back: Boolean, chosen: Boolean, color: Color) {
    val data = when {
        back -> "M19 12H4m7-7-7 7 7 7"
        page == MovieFilterPage.Order -> "M7 3v18m-4-4 4 4 4-4M17 21V3m-4 4 4-4 4 4"
        page == MovieFilterPage.Time -> "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M12 7v5l3 2"
        page == MovieFilterPage.Decade -> "M4 5h16v16H4zM4 10h16M8 3v4m8-4v4"
        page == MovieFilterPage.Genre -> "M3 4h7v7H3zM14 4h7v7h-7zM3 15h7v6H3zM14 15h7v6h-7z"
        page == MovieFilterPage.Unseen && chosen -> "M3 12l6 6L21 6"
        page == MovieFilterPage.Unseen -> "M3 3l18 18M9 5a12 12 0 0 1 13 7 15 15 0 0 1-3 4M6 7q-3 2-4 5 5 9 15 6M10 10q-2 5 4 4"
        page == MovieFilterPage.Reset -> "M5 5l14 14m0-14L5 19"
        else -> return
    }
    val path = remember(data) { PathParser().parsePathString(data).toPath() }
    Canvas(Modifier.size(21.6.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
