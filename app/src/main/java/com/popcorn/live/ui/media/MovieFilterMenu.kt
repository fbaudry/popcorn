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
import androidx.compose.ui.graphics.RectangleShape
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
            .semantics { contentDescription = label }
            .heightIn(min = if (onClick == null) 30.dp else 36.dp).widthIn(max = 330.dp)
            .background(if (focused) CinemaFocus else Color.White.copy(alpha = .09f), RectangleShape)
            .border(1.dp, if (focused) CinemaFocus else Color.White.copy(alpha = .5f), RectangleShape)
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

internal fun browseFilterLabel(state: MediaUiState): String {
    val count = state.browseOptions.filterCount + if (state.selectedLanguage == null) 0 else 1
    return if (count > 0) "Filtres ($count)" else "Trier et filtrer"
}

private enum class MovieFilterPage(val title: String) {
    Main("Trier et filtrer"), Categories("Catégories"), Languages("Langue"),
    Order("Trier"), Genre("Genre"), Decade("Décennie"), Time("Temps dispo"), Letter("Aller à"),
}

private const val ALL_CHOICES = ""

@Composable
internal fun MovieFilterMenu(
    state: MediaUiState,
    onMenuItemSelected: (String) -> Unit,
    onLanguageSelected: (String?) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onBrowseOptionsChanged: (MediaBrowseOptions) -> Unit = {},
    onJumpTo: (Int) -> Unit = {},
    browseOptionsAvailable: Boolean = false,
    series: Boolean = false,
) {
    var page by remember { mutableStateOf(MovieFilterPage.Main) }
    var lastSubmenu by remember { mutableStateOf<String?>(null) }
    val options = state.browseOptions
    val facets = state.browseFacets
    val choices = remember(page, state.categories, state.languageChoices, series, state.resumeItems.isNotEmpty(), options, facets, browseOptionsAvailable) {
        when (page) {
            MovieFilterPage.Main -> buildList {
                if (browseOptionsAvailable) add(MovieFilterPage.Order.name to "Trier · ${options.order.label}")
                if (facets != null) {
                    if (facets.letterPositions.isNotEmpty()) add(MovieFilterPage.Letter.name to "Aller à…")
                    if (facets.genres.isNotEmpty() || options.genre != null) {
                        val label = options.genre?.let { facets.genres[it] ?: it }
                        add(MovieFilterPage.Genre.name to listOfNotNull("Genre", label).joinToString(" · "))
                    }
                    if (facets.decades.isNotEmpty() || options.decade != null) {
                        add(MovieFilterPage.Decade.name to (options.decade?.let { "Années $it" } ?: "Décennie"))
                    }
                    if (facets.timeChoices.isNotEmpty() || options.maximumMinutes != null) {
                        val label = options.maximumMinutes?.let { "Temps dispo · $it min" } ?: "Temps dispo"
                        add(MovieFilterPage.Time.name to label)
                    }
                    if (facets.canFilterUnseen) add("unseen" to "Non vus")
                }
                if (options != MediaBrowseOptions() || state.selectedLanguage != null) add("reset" to "Effacer les filtres et le tri")
                add(CatalogMenuIds.ALL to if (series) "Toutes les séries" else "Tous les films")
                if (state.resumeItems.isNotEmpty()) add(CatalogMenuIds.RESUME to "À reprendre")
                add(CatalogMenuIds.FAVORITES to "Ma liste")
                if (state.categories.isNotEmpty()) add(MovieFilterPage.Categories.name to "Catégories")
                if (state.languageChoices.isNotEmpty()) add(MovieFilterPage.Languages.name to "Langue")
                add("refresh" to "Actualiser le catalogue")
            }
            MovieFilterPage.Categories -> listOf(CatalogMenuIds.ALL to "Toutes les catégories") + state.categories.map {
                CatalogMenuIds.category(it.id) to catalogMenuLabel(it.name).scopeTitle
            }
            MovieFilterPage.Languages -> listOf(ALL_CHOICES to "Toutes les langues") +
                state.languageChoices.map { it to mediaLanguageLabel(it) }
            MovieFilterPage.Order -> MediaBrowseOrder.entries.filter {
                it != MediaBrowseOrder.Shortest || facets?.durationById?.isNotEmpty() == true || options.order == it
            }.map { it.name to it.label }
            MovieFilterPage.Genre -> listOf(ALL_CHOICES to "Tous les genres") + facets?.genres.orEmpty().toList()
            MovieFilterPage.Decade -> listOf(ALL_CHOICES to "Toutes les décennies") +
                facets?.decades.orEmpty().map { it.toString() to "Années $it" }
            MovieFilterPage.Time -> listOf(ALL_CHOICES to "Sans limite") +
                (facets?.timeChoices.orEmpty() + listOfNotNull(options.maximumMinutes)).distinct().sorted().map {
                    it.toString() to "$it minutes maximum"
                }
            MovieFilterPage.Letter -> facets?.letterPositions.orEmpty().keys.map { it to it }
        }
    }
    val active = when (page) {
        MovieFilterPage.Main -> MovieFilterPage.Order.name.takeIf { browseOptionsAvailable }
            ?: MovieFilterPage.Categories.name.takeIf { state.selectedCategoryId != null } ?: state.selectedMenuItemId
        MovieFilterPage.Categories -> state.selectedCategoryId?.let(CatalogMenuIds::category) ?: CatalogMenuIds.ALL
        MovieFilterPage.Languages -> state.selectedLanguage.orEmpty()
        MovieFilterPage.Order -> options.order.name
        MovieFilterPage.Genre -> options.genre.orEmpty()
        MovieFilterPage.Decade -> options.decade?.toString().orEmpty()
        MovieFilterPage.Time -> options.maximumMinutes?.toString().orEmpty()
        MovieFilterPage.Letter -> choices.firstOrNull()?.first.orEmpty()
    }
    val submenus = MovieFilterPage.entries.drop(1).associateBy { it.name }
    fun back() {
        if (page == MovieFilterPage.Main) onDismiss() else page = MovieFilterPage.Main
    }
    fun select(id: String) {
        when (page) {
            MovieFilterPage.Main -> {
                val submenu = submenus[id]
                if (submenu != null) {
                    lastSubmenu = id
                    page = submenu
                    return
                }
                when (id) {
                    "unseen" -> onBrowseOptionsChanged(options.copy(unseen = !options.unseen))
                    "reset" -> {
                        onBrowseOptionsChanged(MediaBrowseOptions())
                        onLanguageSelected(null)
                    }
                    "refresh" -> if (!state.isRefreshing) onRefresh()
                    else -> onMenuItemSelected(id)
                }
            }
            MovieFilterPage.Categories -> onMenuItemSelected(id)
            MovieFilterPage.Languages -> onLanguageSelected(id.ifEmpty { null })
            MovieFilterPage.Order -> onBrowseOptionsChanged(options.copy(order = MediaBrowseOrder.valueOf(id)))
            MovieFilterPage.Genre -> onBrowseOptionsChanged(options.copy(genre = id.ifEmpty { null }))
            MovieFilterPage.Decade -> onBrowseOptionsChanged(options.copy(decade = id.toIntOrNull()))
            MovieFilterPage.Time -> onBrowseOptionsChanged(options.copy(maximumMinutes = id.toIntOrNull()))
            MovieFilterPage.Letter -> facets?.letterPositions?.get(id)?.let(onJumpTo)
        }
        onDismiss()
    }
    // Keep focus on the panel when a submenu replaces the entire list.
    val focus = remember { FocusRequester() }
    var targeted by remember(page) {
        val initial = if (page == MovieFilterPage.Main) lastSubmenu ?: active else active
        mutableStateOf<String?>(initial)
    }
    fun targetIndex(): Int {
        if (targeted == null || choices.isEmpty()) return -1
        return choices.indexOfFirst { it.first == targeted }.coerceAtLeast(0)
    }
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
                Key.DirectionDown -> if (down) choices.getOrNull(current + 1)?.let { targeted = it.first }
                Key.DirectionLeft -> if (down) back()
                Key.DirectionRight -> if (down && page == MovieFilterPage.Main) {
                    val id = choices.getOrNull(current)?.first
                    if (id != null && id in submenus) select(id)
                }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (event.type == KeyEventType.KeyUp) {
                    val id = choices.getOrNull(current)?.first
                    if (id == null) back() else select(id)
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
                    state.metadata.lastSuccessfulRefreshAt != null -> state.moviePosters.size
                    else -> null
                }
                if (page == MovieFilterPage.Main && count != null && !state.isCatalogPreview && !state.catalogReadFailed) {
                    val total = NumberFormat.getIntegerInstance(Locale.FRANCE).format(count)
                    val unit = if (series) "série" else "film"
                    Text(if (count == 1) "1 $unit" else "$total ${unit}s", color = TextSecondary, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (page == MovieFilterPage.Main && browseOptionsAvailable && facets == null && !state.catalogReadFailed) {
                Text(
                    "Préparation des tris et filtres…", color = TextSecondary,
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 6.dp),
                )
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
                        val submenu = page == MovieFilterPage.Main && id in submenus
                        val checked = if (page == MovieFilterPage.Main) when (id) {
                            MovieFilterPage.Categories.name -> state.selectedCategoryId != null
                            MovieFilterPage.Languages.name -> state.selectedLanguage != null
                            MovieFilterPage.Order.name -> options.order != MediaBrowseOrder.Provider
                            MovieFilterPage.Genre.name -> options.genre != null
                            MovieFilterPage.Decade.name -> options.decade != null
                            MovieFilterPage.Time.name -> options.maximumMinutes != null
                            "unseen" -> options.unseen
                            else -> id == state.selectedMenuItemId
                        } else id == active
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
                            Spacer(Modifier.size(4.dp, 27.dp).background(if (focused) CinemaFocus else Color.Transparent, RectangleShape))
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
