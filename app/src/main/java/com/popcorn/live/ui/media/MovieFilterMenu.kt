package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun MovieFilterLabel(label: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    val color = if (focused) FocusText else TextPrimary
    val action = if (onClick == null) Modifier else Modifier.onFocusChanged { focused = it.isFocused }
        .clickable(role = Role.Button, indication = null, interactionSource = null, onClick = onClick)
    Row(
        modifier.then(action)
            .semantics { contentDescription = if (label == "Filtres") label else "Filtres · $label" }
            .heightIn(min = if (onClick == null) 30.dp else 36.dp).widthIn(max = 330.dp)
            .background(if (focused) CinemaFocus else Color.White.copy(alpha = .09f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = .5f), CircleShape)
            .padding(horizontal = 15.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Canvas(Modifier.size(22.dp, 16.dp)) {
            val stroke = 1.3.dp.toPx()
            val radius = 2.7.dp.toPx()
            for (i in 0..1) {
                val y = size.height * if (i == 0) .25f else .75f
                val x = size.width * if (i == 0) .33f else .67f
                drawLine(color, Offset(0f, y), Offset(x - radius, y), stroke)
                drawLine(color, Offset(x + radius, y), Offset(size.width, y), stroke)
                drawCircle(color, radius, Offset(x, y), style = Stroke(stroke))
            }
        }
        Text(label, color = color, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private enum class MovieFilterPage(val title: String) {
    Main("Filtres"), Categories("Catégories"), Languages("Langue"),
}

@Composable
internal fun MovieFilterMenu(
    state: MediaUiState,
    onMenuItemSelected: (String) -> Unit,
    onLanguageSelected: (String?) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    series: Boolean = false,
) {
    var page by remember { mutableStateOf(MovieFilterPage.Main) }
    var lastSubmenu by remember { mutableStateOf<String?>(null) }
    val choices = remember(page, state.categories, state.languageChoices, series, state.resumeItems.isNotEmpty()) {
        when (page) {
            MovieFilterPage.Main -> buildList {
                add(CatalogMenuIds.ALL to if (series) "Toutes les séries" else "Tous les films")
                if (state.resumeItems.isNotEmpty()) add(CatalogMenuIds.RESUME to "À reprendre")
                add(CatalogMenuIds.FAVORITES to "Ma liste")
                if (state.categories.isNotEmpty()) add("categories" to "Catégories")
                if (state.languageChoices.isNotEmpty()) add("languages" to "Langue")
                add("refresh" to "Actualiser le catalogue")
            }
            MovieFilterPage.Categories -> listOf(CatalogMenuIds.ALL to "Toutes les catégories") + state.categories.map {
                CatalogMenuIds.category(it.id) to catalogMenuLabel(it.name).scopeTitle
            }
            MovieFilterPage.Languages -> listOf("" to "Toutes les langues") + state.languageChoices.map { it to mediaLanguageLabel(it) }
        }
    }
    val active = when (page) {
        MovieFilterPage.Main -> if (state.selectedCategoryId != null) "categories" else state.selectedMenuItemId
        MovieFilterPage.Categories -> state.selectedCategoryId?.let(CatalogMenuIds::category) ?: CatalogMenuIds.ALL
        MovieFilterPage.Languages -> state.selectedLanguage.orEmpty()
    }
    fun back() {
        if (page == MovieFilterPage.Main) onDismiss() else page = MovieFilterPage.Main
    }
    fun select(id: String) {
        when {
            page == MovieFilterPage.Languages -> onLanguageSelected(id.ifEmpty { null })
            id == "categories" || id == "languages" -> {
                lastSubmenu = id
                page = if (id == "categories") MovieFilterPage.Categories else MovieFilterPage.Languages
                return
            }
            id == "refresh" -> if (!state.isRefreshing) onRefresh()
            else -> onMenuItemSelected(id)
        }
        onDismiss()
    }
    // Keep focus on the panel when a submenu replaces the entire list.
    val focus = remember { FocusRequester() }
    var targeted by remember(page) {
        val initial = if (page == MovieFilterPage.Main) lastSubmenu ?: active else active
        mutableStateOf<String?>(initial)
    }
    fun targetIndex() = if (targeted == null) -1 else choices.indexOfFirst { it.first == targeted }.coerceAtLeast(0)
    val index = targetIndex()
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = ::back)
    Box(
        Modifier.fillMaxSize().focusRequester(focus).background(
            Brush.horizontalGradient(.38f to Color.Transparent, .63f to Color.Black.copy(alpha = .975f), 1f to Color.Black),
        ).onPreviewKeyEvent { event ->
            val down = event.type == KeyEventType.KeyDown
            val current = targetIndex()
            when (event.key) {
                Key.DirectionUp -> if (down && current >= 0) targeted = choices.getOrNull(current - 1)?.first
                Key.DirectionDown -> if (down && current < choices.lastIndex) targeted = choices[current + 1].first
                Key.DirectionLeft -> if (down) back()
                Key.DirectionRight -> if (down && page == MovieFilterPage.Main) {
                    val id = targeted
                    if (id == "categories" || id == "languages") select(id)
                }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (event.type == KeyEventType.KeyUp) {
                    if (current < 0) back() else select(choices[current].first)
                }
                else -> return@onPreviewKeyEvent false
            }
            true
        }.focusable().padding(end = 62.dp, top = 104.dp, bottom = 36.dp),
        contentAlignment = Alignment.TopEnd,
    ) {
        Column(Modifier.fillMaxWidth(.34f)) {
            val backFocused = index < 0
            Text(
                if (page == MovieFilterPage.Main) "‹  Retour" else "‹  Filtres",
                Modifier.focusProperties { canFocus = false }
                    .clickable(role = Role.Button, indication = null, interactionSource = null, onClick = ::back)
                    .padding(vertical = 8.dp),
                color = if (backFocused) CinemaFocus else TextSecondary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (backFocused) FontWeight.Bold else FontWeight.Normal,
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(page.title, Modifier.weight(1f), color = TextPrimary, style = MaterialTheme.typography.displaySmall)
                val count = when {
                    active == CatalogMenuIds.RESUME -> state.resumeItems.size
                    state.movieNavigation != null -> state.movieNavigation.total
                    state.metadata.lastSuccessfulRefreshAt != null -> state.visibleItems.size
                    else -> null
                }
                if (page == MovieFilterPage.Main && count != null && !state.isCatalogPreview && !state.catalogReadFailed) {
                    val total = NumberFormat.getIntegerInstance(Locale.FRANCE).format(count)
                    val unit = if (series) "série" else "film"
                    Text(if (count == 1) "1 $unit" else "$total ${unit}s", color = TextSecondary, style = MaterialTheme.typography.titleMedium)
                }
            }
            key(page) {
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 2).coerceAtLeast(0))
                LaunchedEffect(index) {
                    if (index < 0) return@LaunchedEffect
                    val layout = listState.layoutInfo
                    val row = layout.visibleItemsInfo.firstOrNull { it.index == index }
                    if (row == null || row.offset < 0 || row.offset + row.size > layout.viewportEndOffset) {
                        listState.scrollToItem((index - 2).coerceAtLeast(0))
                    }
                }
                LazyColumn(state = listState) {
                    itemsIndexed(choices, key = { _, choice -> choice.first }) { i, (id, label) ->
                        val submenu = page == MovieFilterPage.Main && (id == "categories" || id == "languages")
                        val checked = id == active || (id == "languages" && page == MovieFilterPage.Main && state.selectedLanguage != null)
                        val focused = index == i
                        val color = if (focused) CinemaFocus else TextPrimary
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .focusProperties { canFocus = false }
                                .semantics { selected = checked }
                                .clickable(role = Role.Button, indication = null, interactionSource = null) { select(id) }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Spacer(Modifier.size(4.dp, 27.dp).background(if (focused) CinemaFocus else Color.Transparent, CircleShape))
                            Text(
                                label, Modifier.weight(1f), color = color,
                                style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
                            )
                            if (checked) Icon(Icons.Rounded.Check, "Sélectionné", Modifier.size(21.dp), tint = color)
                            if (submenu) Text("›", color = color, style = MaterialTheme.typography.headlineLarge)
                        }
                    }
                }
            }
        }
    }
}
