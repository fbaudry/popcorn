package com.popcorn.live.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.PageNavigation
import com.popcorn.live.ui.media.movieDubLabel
import com.popcorn.live.ui.media.movieTimeLabel
import com.popcorn.live.ui.media.rememberLoadedMediaCard
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
private val searchEase = CubicBezierEasing(.19f, .83f, .3f, 1f)
private val ring = Color(0xFFF0F5FF)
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
    val slide = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        launch { fade.animateTo(1f, tween(240)) }
        slide.animateTo(1f, tween(365, easing = searchEase))
    }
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
        modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF171D2A), Color(0xFF0A0C12))))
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
    ) {
        CatalogSearchHeader(listOfNotNull(scopeLabel, languageLabel).joinToString(" · "))
        Row(
            Modifier.fillMaxSize().graphicsLayer {
                translationY = -.04f * size.height * (1f - slide.value)
                alpha = fade.value
            }.padding(start = 56.dp, end = 56.dp, top = 129.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SearchKeyboard(query, state, ::type, ::enterResults)
            Column(Modifier.width(712.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SearchHeading(tabs, activeTab, state, query, navigation?.total ?: items.size, start, isApproximate, ::selectTab)
                if (items.isNotEmpty()) {
                    val first = (state.resultIndex - 2).coerceIn(0, (items.size - WINDOW_SIZE).coerceAtLeast(0))
                    for (index in first until minOf(first + WINDOW_SIZE, items.size)) {
                        val item = items[index]
                        key(resultKey(item)) {
                            val row = remember(item, resultRow) { resultRow(item) }
                            SearchMatch(row, row.kind ?: kind, row.cardRevision ?: cardRevision,
                                state.area == SearchFocusArea.Results && index == state.resultIndex) { open(index) }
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
                        color = TextSecondary, fontSize = 22.sp,
                    )
                }
                if (canExpand || catalogReadFailed) {
                    Text(
                        if (catalogReadFailed) "OK    Réessayer" else "OK    ${expandLabel ?: "Chercher partout"}",
                        Modifier.searchTarget(state.area == SearchFocusArea.Expand, ::expand)
                            .background(if (state.area == SearchFocusArea.Expand) ring else CinemaGold)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF291C0D),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchKeyboard(query: String, state: CatalogSearchFocusState, type: (Int) -> Unit, enter: () -> Unit) {
    Column(Modifier.width(397.dp)) {
        val active = state.area == SearchFocusArea.Field
        Row(
            Modifier.fillMaxWidth().height(64.dp).searchTarget(active, enter)
                .border(if (active) 3.dp else 1.dp, if (active) ring else Color.White.copy(.26f))
                .background(Color(0xFF212732)).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(24.dp), tint = TextPrimary)
            Text(query.ifEmpty { "Rechercher" }, color = if (query.isEmpty()) TextSecondary else TextPrimary,
                fontSize = 25.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            repeat(7) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    repeat(if (row == 6) 3 else 6) { col ->
                        val index = row * 6 + col
                        SearchKey(index, state, Modifier.weight(1f).height(49.dp)) { type(index) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchKey(index: Int, state: CatalogSearchFocusState, modifier: Modifier, click: () -> Unit) {
    val active by remember(index, state) { derivedStateOf { state.area == SearchFocusArea.Keyboard && state.letter == index } }
    val zoom = animateFloatAsState(if (active) 1.055f else 1f, tween(210, easing = searchEase), label = "key")
    Box(
        modifier.searchTarget(active, click).graphicsLayer { scaleX = zoom.value; scaleY = scaleX }
            .background(if (active) Color(0xFFE5EAF2) else Color(0xFF242831)),
        contentAlignment = Alignment.Center,
    ) {
        Text(searchKeys[index], color = if (active) Color(0xFF111419) else TextPrimary,
            fontWeight = FontWeight.SemiBold, fontSize = if (index < 36) 23.sp else 18.sp)
    }
}

@Composable
private fun SearchHeading(
    tabs: List<String>, active: Int, state: CatalogSearchFocusState, query: String, total: Int,
    start: Int, approximate: Boolean, choose: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(66.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (tabs.size > 1) {
            tabs.forEachIndexed { index, text ->
                val hot = state.area == SearchFocusArea.Tabs && state.tab == index
                val selected = index == active
                val surface = when {
                    hot -> CinemaGold
                    selected -> Color(0xFF30261C)
                    else -> Color(0xFF171820)
                }
                Text(
                    text, Modifier.widthIn(max = 178.dp).searchTarget(hot) { choose(index) }.semantics { this.selected = selected }
                        .background(surface).border(1.dp, if (hot) Color.White else Color.White.copy(.15f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    color = if (hot) Color(0xFF2C1F11) else if (selected) CinemaGold else TextPrimary,
                    fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(if (query.isBlank()) "À découvrir" else "Résultats", color = TextPrimary,
                fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        val count = when {
            total == 0 -> ""
            state.area == SearchFocusArea.Results -> "${start + state.resultIndex + 1} / $total"
            approximate -> "Titres proches"
            tabs.size == 1 -> "$total titre${if (total == 1) "" else "s"}"
            else -> ""
        }
        Spacer(Modifier.weight(1f))
        Text(count, color = TextSecondary, fontSize = 18.sp, maxLines = 1)
    }
}

@Composable
private fun SearchMatch(row: CatalogSearchResult, kind: CatalogSearchKind, revision: Long?, hot: Boolean, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(76.dp).searchTarget(hot, click)
            .background(if (hot) Color(0xFF292F39) else Color(0xFF1A1F28))
            .then(if (hot) Modifier.border(2.dp, ring) else Modifier)
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp),
    ) {
        val live = kind == CatalogSearchKind.Live
        val art = Modifier.width(110.dp).height(63.dp)
        if (live) {
            ChannelLogo(row.title, row.imageUrl, sources = row.channelSources, modifier = art, framed = false, contentPadding = 3.dp)
        } else {
            val mediaKind = if (kind == CatalogSearchKind.Movies) MediaKind.Movies else MediaKind.Series
            val url = row.imageUrl ?: rememberLoadedMediaCard(mediaKind, row.key.substringAfterLast(':').toIntOrNull(), revision).item?.posterUrl
            if (url.isNullOrBlank()) Box(art.background(Color(0xFF222A38)))
            else AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = art)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(row.title, color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val label = when (kind) {
                CatalogSearchKind.Live -> if (row.key.startsWith("programme:")) null else "Chaîne"
                CatalogSearchKind.Movies -> "Film"
                CatalogSearchKind.Series -> "Série"
            }
            val edition = if (row.versionLabels.isNotEmpty() || row.resumePositionMillis != null) row.movieVersionLine(null) else null
            Text((listOfNotNull(label) + row.metadata + listOfNotNull(edition)).joinToString(" · "),
                color = Color(0xFFBBC4D0), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(row.actionLabel ?: if (live) "Direct" else "Voir la fiche", fontSize = 16.sp,
            color = if (live) Color(0xFFFF9BA4) else Color(0xFFC5D1DF), maxLines = 1)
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
