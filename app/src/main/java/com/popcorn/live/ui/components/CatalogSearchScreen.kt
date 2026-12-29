package com.popcorn.live.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.PageNavigation
import com.popcorn.live.ui.media.movieDubLabel
import com.popcorn.live.ui.media.movieTimeLabel
import com.popcorn.live.ui.media.rememberLoadedMediaCard
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.LiveRed
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class CatalogSearchKind(internal val title: String, internal val placeholder: String, internal val everything: String) {
    Live("Chaînes", "Nom de la chaîne", "Toutes les chaînes"),
    Movies("Films", "Titre du film", "Tous les films"),
    Series("Séries", "Titre de la série", "Toutes les séries"),
}

data class CatalogSearchResult(
    val key: String,
    val title: String,
    val imageUrl: String? = null,
    val metadata: List<String> = emptyList(),
    val versionLabels: List<String> = emptyList(),
    val resumePositionMillis: Long? = null,
    val channelSources: List<LiveChannelVariant> = emptyList(),
    val kind: CatalogSearchKind? = null,
    val actionLabel: String? = null,
    val cardRevision: Long? = null,
)

internal enum class SearchFocusArea { Field, Keyboard, Results, Expand, Tabs }

private val searchKeys = "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890".map(Char::toString) + listOf("Espace", "Effacer", "Vider")
private val searchShape = RoundedCornerShape(8.dp)
private val directions = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)
private val acceptKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
private const val WINDOW_SIZE = 5

class CatalogSearchFocusState internal constructor() {
    internal var area by mutableStateOf(SearchFocusArea.Field)
    internal var letter by mutableIntStateOf(0)
    internal var tab by mutableIntStateOf(0)
    internal var resultIndex by mutableIntStateOf(0)
    internal var resultKey: String? = null
    internal var firstVisibleIndex = 0

    internal fun clearResults() {
        resultKey = null
        resultIndex = 0
        firstVisibleIndex = 0
    }

    fun reset() {
        area = SearchFocusArea.Field
        letter = 0
        tab = 0
        clearResults()
    }
}

private val SearchFocusSaver = mapSaver<CatalogSearchFocusState>(
    save = {
        mapOf("area" to it.area.name, "letter" to it.letter, "tab" to it.tab,
            "result" to it.resultKey, "index" to it.resultIndex)
    },
    restore = { saved ->
        CatalogSearchFocusState().apply {
            area = SearchFocusArea.entries.find { it.name == saved["area"] } ?: SearchFocusArea.Field
            letter = saved["letter"] as? Int ?: 0
            tab = saved["tab"] as? Int ?: 0
            resultKey = saved["result"] as String?
            resultIndex = saved["index"] as? Int ?: 0
        }
    },
)

@Composable
fun rememberCatalogSearchFocusState(): CatalogSearchFocusState =
    rememberSaveable(saver = SearchFocusSaver) { CatalogSearchFocusState() }

private fun Modifier.searchTarget(active: Boolean, click: () -> Unit) = semantics(mergeDescendants = true) {
    role = Role.Button
    focused = active
    onClick { click(); true }
}

/** A single input target keeps repeated D-pad events ordered even across result window changes. */
@Composable
internal fun <T> CatalogSearchScreen(
    kind: CatalogSearchKind,
    query: String,
    scopeLabel: String,
    results: List<T>,
    resultKey: (T) -> String,
    resultRow: (T) -> CatalogSearchResult,
    cardRevision: Long?,
    onQueryChange: (String) -> Unit,
    onResultSelected: (T) -> Unit,
    onKindSelected: (CatalogSearchKind) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onExpandScope: (() -> Unit)? = null,
    languageLabel: String? = null,
    isLoading: Boolean = false,
    focusState: CatalogSearchFocusState = rememberCatalogSearchFocusState(),
    isApproximate: Boolean = false,
    catalogReadFailed: Boolean = false,
    navigation: PageNavigation? = null,
    contextualTabs: List<ContextualSearchTab>? = null,
    selectedScope: ContextualSearchScope? = null,
    onScopeSelected: (ContextualSearchScope) -> Unit = {},
    expandLabel: String? = null,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val state = focusState
    val items = if (isLoading) emptyList() else results
    val tabs = contextualTabs?.map { it.label } ?: CatalogSearchKind.entries.map { it.title }
    val activeTab = (contextualTabs?.indexOfFirst { it.scope == selectedScope } ?: kind.ordinal).coerceAtLeast(0)
    val nextTab = contextualTabs?.indexOfFirst { it.scope > (selectedScope ?: it.scope) && (it.count ?: 0) > 0 }
        ?.takeIf { it >= 0 }
    val canExpand = items.isEmpty() && !isLoading && onExpandScope != null
    val start = navigation?.start ?: 0
    var pending by remember(query, selectedScope) { mutableIntStateOf(0) }
    var input by remember(query) { mutableStateOf(query) }

    fun changeQuery(text: String) {
        if (input == text || text.length > 50) return
        input = text
        state.clearResults()
        onQueryChange(text)
    }
    fun erase() {
        if (input.isNotEmpty()) changeQuery(input.substring(0, input.offsetByCodePoints(input.length, -1)))
    }
    fun type(index: Int) {
        state.area = SearchFocusArea.Keyboard
        state.letter = index
        when (index) {
            36 -> changeQuery("$input ")
            37 -> erase()
            38 -> changeQuery("")
            else -> changeQuery(input + searchKeys[index])
        }
    }
    fun selectTab(index: Int) {
        state.area = SearchFocusArea.Field
        state.clearResults()
        if (contextualTabs != null) contextualTabs.getOrNull(index)?.let { onScopeSelected(it.scope) }
        else CatalogSearchKind.entries.getOrNull(index)?.let(onKindSelected)
    }
    fun expand() {
        state.area = SearchFocusArea.Field
        state.clearResults()
        if (catalogReadFailed) onRetry() else onExpandScope?.invoke()
    }
    fun select(index: Int) {
        if (index !in items.indices) return
        state.area = SearchFocusArea.Results
        state.resultIndex = index
        state.resultKey = resultKey(items[index])
        state.firstVisibleIndex = start + (index - 2).coerceIn(0, (items.size - WINDOW_SIZE).coerceAtLeast(0))
        navigation?.select(index, 0)
    }
    fun open(index: Int) {
        if (index in items.indices) {
            select(index)
            onResultSelected(items[index])
        }
    }
    fun enterResults() {
        when {
            items.isNotEmpty() -> select(state.resultIndex.coerceIn(items.indices))
            catalogReadFailed -> state.area = SearchFocusArea.Expand
            canExpand && nextTab != null -> {
                state.tab = nextTab
                state.area = SearchFocusArea.Tabs
            }
            canExpand -> state.area = SearchFocusArea.Expand
            else -> state.area = SearchFocusArea.Field
        }
    }
    fun enterTabs() {
        state.tab = if (items.isEmpty()) nextTab ?: activeTab else activeTab
        state.area = if (tabs.size > 1) SearchFocusArea.Tabs else SearchFocusArea.Field
    }
    fun move(key: Key) {
        pending = 0
        val dx = when (key) { Key.DirectionRight -> 1; Key.DirectionLeft -> -1; else -> 0 }
        val dy = when (key) { Key.DirectionDown -> 1; Key.DirectionUp -> -1; else -> 0 }
        val ok = key in acceptKeys
        when (state.area) {
            SearchFocusArea.Field -> when {
                dy < 0 -> enterTabs()
                dy > 0 -> state.area = SearchFocusArea.Keyboard
                ok && items.isEmpty() && (catalogReadFailed || canExpand) -> expand()
                (ok || dx > 0) && items.isEmpty() && tabs.size > 1 -> enterTabs()
                ok && items.isEmpty() -> state.area = SearchFocusArea.Keyboard
                ok || dx > 0 -> enterResults()
            }
            SearchFocusArea.Tabs -> when {
                ok -> selectTab(state.tab)
                dy > 0 -> if (items.isEmpty()) state.area = SearchFocusArea.Field else enterResults()
                dx != 0 -> state.tab = (state.tab + dx).coerceIn(tabs.indices)
            }
            SearchFocusArea.Keyboard -> {
                val row = state.letter / 6
                val col = state.letter % 6
                val last = if (row == 6) 2 else 5
                when {
                    ok -> type(state.letter)
                    dx > 0 && col == last -> enterResults()
                    dx != 0 -> state.letter = row * 6 + (col + dx).coerceIn(0, last)
                    dy < 0 && row == 0 -> state.area = SearchFocusArea.Field
                    dy < 0 -> state.letter = if (row == 6) 30 + 2 * col else state.letter - 6
                    dy > 0 && row < 6 -> state.letter = if (row == 5) 36 + col / 2 else state.letter + 6
                }
            }
            SearchFocusArea.Results -> {
                val index = state.resultIndex
                when {
                    dx < 0 -> state.area = SearchFocusArea.Keyboard
                    ok -> open(index)
                    dy == 0 -> Unit
                    index + dy in items.indices -> select(index + dy)
                    navigation != null && (if (dy < 0) navigation.previous else navigation.next) -> {
                        pending = dy
                        navigation.select(index, dy)
                    }
                    dy < 0 -> enterTabs()
                    catalogReadFailed -> state.area = SearchFocusArea.Expand
                }
            }
            SearchFocusArea.Expand -> when {
                ok -> expand()
                dx < 0 -> state.area = SearchFocusArea.Keyboard
                dy < 0 -> if (items.isEmpty()) enterTabs() else select(items.lastIndex)
            }
        }
    }
    // Resolve a saved identity once per snapshot. Cursor movement is always O(1).
    LaunchedEffect(items, isLoading, navigation) {
        if (isLoading || state.area != SearchFocusArea.Results) return@LaunchedEffect
        val saved = state.resultKey
        val index = state.resultIndex.takeIf { it in items.indices && resultKey(items[it]) == saved }
            ?: withContext(Dispatchers.Default) { items.indexOfFirst { resultKey(it) == saved } }
        if (saved != state.resultKey || state.area != SearchFocusArea.Results) return@LaunchedEffect
        if (index < 0) {
            state.clearResults()
            state.area = SearchFocusArea.Field
        } else {
            select((index + pending).coerceIn(items.indices))
        }
        pending = 0
    }
    BackHandler(onBack = onBack)
    Box(
        modifier.fillMaxSize().background(Obsidian)
            .focusRequester(focus).onPreviewKeyEvent { event ->
                if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return@onPreviewKeyEvent false
                val key = event.key
                // The long Up that opened search may still be repeating.
                if (key == Key.DirectionUp && event.nativeKeyEvent.repeatCount > 0 && state.area == SearchFocusArea.Field) {
                    return@onPreviewKeyEvent true
                }
                if (key in directions || key in acceptKeys) {
                    if (event.type == KeyEventType.KeyDown && (key !in acceptKeys || event.nativeKeyEvent.repeatCount == 0)) move(key)
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = event.nativeKeyEvent.unicodeChar
                when {
                    key == Key.Backspace -> { state.area = SearchFocusArea.Field; erase() }
                    Character.isValidCodePoint(code) && !Character.isISOControl(code) -> {
                        state.area = SearchFocusArea.Field
                        changeQuery(input + String(Character.toChars(code)))
                    }
                    else -> return@onPreviewKeyEvent false
                }
                true
            }.focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxSize(.9f)) {
            CatalogSearchHeader(listOfNotNull(scopeLabel, languageLabel).joinToString(" · "))
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxSize().background(SurfaceLow, RoundedCornerShape(16.dp)).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                SearchKeyboard(query, state, ::type, ::enterResults, Modifier.weight(.36f))
                Column(Modifier.weight(.64f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SearchHeading(tabs, activeTab, state, query, navigation?.total ?: items.size, start, isApproximate, ::selectTab)
                    if (items.isNotEmpty()) {
                        val first = (state.resultIndex - 2).coerceIn(0, (items.size - WINDOW_SIZE).coerceAtLeast(0))
                        for (index in first until minOf(first + WINDOW_SIZE, items.size)) {
                            val item = items[index]
                            key(resultKey(item)) {
                                val row = remember(item, resultRow) { resultRow(item) }
                                SearchMatch(
                                    row, row.kind ?: kind, row.cardRevision ?: cardRevision,
                                    state.area == SearchFocusArea.Results && index == state.resultIndex,
                                    Modifier.weight(1f, fill = false).heightIn(max = 88.dp).fillMaxHeight(),
                                ) { open(index) }
                            }
                        }
                    } else {
                        Text(
                            when {
                                isLoading -> "Recherche en cours…"
                                catalogReadFailed -> "Catalogue indisponible"
                                canExpand -> "Aucun résultat ici."
                                query.isBlank() -> "Saisis les premières lettres avec la télécommande."
                                else -> "Aucun résultat. Essaie un autre titre ou une chaîne."
                            },
                            color = TextSecondary, style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    if (canExpand || catalogReadFailed) {
                        Text(
                            if (catalogReadFailed) "OK    Réessayer" else "OK    ${expandLabel ?: "Chercher partout"}",
                            Modifier.searchTarget(state.area == SearchFocusArea.Expand, ::expand)
                                .searchSurface(state.area == SearchFocusArea.Expand)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // Keep the five line slots even when there are only a few matches.
                    if (items.size in 1 until WINDOW_SIZE) Spacer(Modifier.weight((WINDOW_SIZE - items.size).toFloat()))
                }
            }
        }
    }
}

private fun Modifier.searchSurface(active: Boolean, selected: Boolean = false): Modifier =
    background(if (active || selected) SurfaceHighest else SurfaceHigh, searchShape)
        .border(if (active) 2.dp else 1.dp, if (active) Accent else OutlineGhost, searchShape)

@Composable
private fun SearchKeyboard(
    query: String, state: CatalogSearchFocusState, type: (Int) -> Unit, enter: () -> Unit, modifier: Modifier,
) {
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val active = state.area == SearchFocusArea.Field
        Row(
            Modifier.fillMaxWidth().height(48.dp).searchTarget(active, enter)
                .searchSurface(active).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = TextPrimary)
            Text(query.ifEmpty { "Rechercher" }, color = if (query.isEmpty()) TextSecondary else TextPrimary,
                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        repeat(7) { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(if (row == 6) 3 else 6) { col ->
                    val index = row * 6 + col
                    SearchKey(index, state, Modifier.weight(1f).fillMaxHeight()) { type(index) }
                }
            }
        }
    }
}

@Composable
private fun SearchKey(index: Int, state: CatalogSearchFocusState, modifier: Modifier, click: () -> Unit) {
    val active by remember(index, state) { derivedStateOf { state.area == SearchFocusArea.Keyboard && state.letter == index } }
    Box(modifier.searchTarget(active, click).searchSurface(active), contentAlignment = Alignment.Center) {
        Text(searchKeys[index], color = TextPrimary,
            style = if (index < 36) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SearchHeading(
    tabs: List<String>, active: Int, state: CatalogSearchFocusState, query: String, total: Int,
    start: Int, approximate: Boolean, choose: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (tabs.size > 1) {
            tabs.forEachIndexed { index, text ->
                val hot = state.area == SearchFocusArea.Tabs && state.tab == index
                val selected = index == active
                Text(
                    text, Modifier.weight(1f, fill = false).searchTarget(hot) { choose(index) }
                        .semantics { this.selected = selected }.searchSurface(hot, selected)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    color = if (selected) Accent else TextPrimary, style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(if (query.isBlank()) "À découvrir" else "Résultats", color = TextPrimary,
                style = MaterialTheme.typography.displaySmall)
        }
        val count = when {
            total == 0 -> ""
            state.area == SearchFocusArea.Results -> "${start + state.resultIndex + 1} / $total"
            approximate -> "Titres proches"
            tabs.size == 1 -> "$total titre${if (total == 1) "" else "s"}"
            else -> ""
        }
        if (tabs.size <= 1) Spacer(Modifier.weight(1f))
        if (count.isNotEmpty()) Text(count, color = TextSecondary, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}

@Composable
private fun SearchMatch(
    row: CatalogSearchResult, kind: CatalogSearchKind, revision: Long?, hot: Boolean,
    modifier: Modifier, click: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().searchTarget(hot, click).searchSurface(hot)
            .padding(start = 5.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val live = kind == CatalogSearchKind.Live
        val art = Modifier.fillMaxHeight().aspectRatio(16f / 9f)
        if (live) {
            ChannelLogo(row.title, row.imageUrl, sources = row.channelSources, modifier = art, framed = false, contentPadding = 3.dp)
        } else {
            val mediaKind = if (kind == CatalogSearchKind.Movies) MediaKind.Movies else MediaKind.Series
            val url = row.imageUrl ?: rememberLoadedMediaCard(mediaKind, row.key.substringAfterLast(':').toIntOrNull(), revision).item?.posterUrl
            if (url.isNullOrBlank()) Box(art.background(Obsidian))
            else AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = art)
        }
        Column(Modifier.weight(1f)) {
            Text(row.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val label = when (kind) {
                CatalogSearchKind.Live -> if (row.key.startsWith("programme:")) null else "Chaîne"
                CatalogSearchKind.Movies -> "Film"
                CatalogSearchKind.Series -> "Série"
            }
            val edition = if (row.versionLabels.isNotEmpty() || row.resumePositionMillis != null) row.movieVersionLine(null) else null
            Text((listOfNotNull(label) + row.metadata + listOfNotNull(edition)).joinToString(" · "),
                color = TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(row.actionLabel ?: if (live) "Direct" else "Voir la fiche", style = MaterialTheme.typography.titleSmall,
            color = if (live) LiveRed else Accent, maxLines = 1)
    }
}

internal fun CatalogSearchResult.movieVersionLine(genre: String?): String = buildList {
    val dub = movieDubLabel(versionLabels)
    if (dub != null) {
        add(dub)
        add(if ("VFF" in versionLabels) "VFF" else "VFQ")
    } else addAll(versionLabels)
    if (isEmpty()) add("Version non précisée")
    resumePositionMillis?.takeIf { it > 0L }?.let { add(movieTimeLabel(it)) }
    if (versionLabels.isEmpty() && !genre.isNullOrBlank()) add(genre)
}.joinToString(" · ")
