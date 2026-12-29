package com.popcorn.live.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.catalog.PageNavigation
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.MovieAction
import com.popcorn.live.ui.media.MovieCatalogPanorama
import com.popcorn.live.ui.media.MovieOpenHint
import com.popcorn.live.ui.media.MoviePreview
import com.popcorn.live.ui.media.mediaLanguageLabel
import com.popcorn.live.ui.media.movieDubLabel
import com.popcorn.live.ui.media.movieTimeLabel
import com.popcorn.live.ui.media.rememberLoadedMediaCard
import com.popcorn.live.ui.navigation.TvTab
import com.popcorn.live.ui.navigation.catalogMenuLabel
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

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

internal enum class SearchFocusArea { Keyboard, Results, Expand, Back, Tabs }

class CatalogSearchFocusState internal constructor() {
    internal var area by mutableStateOf(SearchFocusArea.Keyboard)
    internal var keyboardKey by mutableStateOf("A")
    internal var resultKey by mutableStateOf<String?>(null)
    internal var firstVisibleKey: String? = null
    internal var firstVisibleIndex = 0
    internal var firstVisibleOffset = 0

    fun reset() {
        area = SearchFocusArea.Keyboard
        keyboardKey = "A"
        resultKey = null
        firstVisibleKey = null
        firstVisibleIndex = 0
        firstVisibleOffset = 0
    }
}

private val SearchFocusSaver = mapSaver<CatalogSearchFocusState>(
    save = {
        mapOf(
            "area" to it.area.name,
            "keyboard" to it.keyboardKey,
            "result" to it.resultKey,
            "first" to it.firstVisibleKey,
            "index" to it.firstVisibleIndex,
            "offset" to it.firstVisibleOffset,
        )
    },
    restore = { saved ->
        CatalogSearchFocusState().apply {
            area = SearchFocusArea.valueOf(saved.getValue("area") as String)
            keyboardKey = saved.getValue("keyboard") as String
            resultKey = saved["result"] as String?
            firstVisibleKey = saved["first"] as String?
            firstVisibleIndex = saved.getValue("index") as Int
            firstVisibleOffset = saved.getValue("offset") as Int
        }
    },
)

@Composable
fun rememberCatalogSearchFocusState(): CatalogSearchFocusState =
    rememberSaveable(saver = SearchFocusSaver) { CatalogSearchFocusState() }

private const val SPACE = "space"
private const val ERASE = "erase"
private const val CLEAR = "clear"
private val searchKeyboardRows = listOf("ABCDEFGH", "IJKLMNOP", "QRSTUVWX", "YZ012345", "6789-+'&")
    .map { row -> row.map(Char::toString) } + listOf(listOf(SPACE, ERASE, CLEAR))
private val directionKeys = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

private data class SearchResultFocus(val key: String, val restoreViewport: Boolean = false)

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
    preview: @Composable (T) -> MoviePreview? = { null },
    contextualTabs: List<ContextualSearchTab>? = null,
    selectedScope: ContextualSearchScope? = null,
    onScopeSelected: (ContextualSearchScope) -> Unit = {},
    expandLabel: String? = null,
) {
    val hasQuery = remember(query) { !CatalogSearchQuery(query).isBlank }
    // A contextual search can still return titles from the other catalogues.
    val visibleResults = if (hasQuery && !isLoading && (!catalogReadFailed || contextualTabs != null)) results else emptyList()
    val canRetry = hasQuery && catalogReadFailed
    val tabs = remember { CatalogSearchKind.entries.associateWith { FocusRequester() } }
    val scopeTabs = remember { ContextualSearchScope.entries.associateWith { FocusRequester() } }
    val currentTab = selectedScope?.let(scopeTabs::getValue) ?: tabs.getValue(kind)
    val canExpand = hasQuery && !isLoading && onExpandScope != null
    val keyboardFocus = remember { searchKeyboardRows.flatten().associateWith { FocusRequester() } }
    val backFocus = remember { FocusRequester() }
    val expandFocus = remember { FocusRequester() }
    val resultFocus = remember { mutableStateMapOf<String, FocusRequester>() }
    val start = navigation?.start ?: 0
    val listState = key(query, scopeLabel, languageLabel, selectedScope) {
        rememberLazyListState((focusState.firstVisibleIndex - start).coerceAtLeast(0), focusState.firstVisibleOffset)
    }
    var pendingPage by remember(query, scopeLabel, languageLabel, cardRevision, selectedScope) {
        mutableStateOf<Triple<PageNavigation, String, Int>?>(null)
    }
    val initialArea = remember { focusState.area }
    val initialResultKey = remember { focusState.resultKey.takeIf { initialArea == SearchFocusArea.Results } }
    var requestedResult by remember {
        mutableStateOf(initialResultKey?.let { SearchResultFocus(it, restoreViewport = true) })
    }

    fun focusKeyboard() {
        requestedResult = null
        pendingPage = null
        keyboardFocus.getValue(focusState.keyboardKey).requestFocus()
    }

    fun focusResult(result: T) {
        val key = resultKey(result)
        requestedResult = if (resultFocus[key]?.requestFocus(FocusDirection.Enter) == true) null else SearchResultFocus(key)
    }

    fun enterResults() {
        val firstResult = visibleResults.firstOrNull()
        if (firstResult != null) focusResult(firstResult)
        else if (canExpand || canRetry) expandFocus.requestFocus()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        when (initialArea) {
            SearchFocusArea.Back -> backFocus.requestFocus()
            SearchFocusArea.Tabs -> currentTab.requestFocus()
            SearchFocusArea.Expand -> if (canExpand || canRetry) expandFocus.requestFocus() else focusKeyboard()
            SearchFocusArea.Keyboard -> focusKeyboard()
            SearchFocusArea.Results -> {
                if (initialResultKey == null || (isLoading && requestedResult != null)) {
                    keyboardFocus.getValue(focusState.keyboardKey).requestFocus()
                }
            }
        }
    }

    LaunchedEffect(navigation, pendingPage, focusState.area) {
        val (origin, key, step) = pendingPage ?: return@LaunchedEffect
        if (navigation === origin) return@LaunchedEffect
        if (focusState.area != SearchFocusArea.Results || navigation?.failed == true) {
            pendingPage = null
            return@LaunchedEffect
        }
        val index = visibleResults.indexOfFirst { resultKey(it) == key }
        if (index < 0) {
            pendingPage = null
            return@LaunchedEffect
        }
        val target = visibleResults.getOrNull(index + step) ?: return@LaunchedEffect
        pendingPage = null
        focusResult(target)
    }

    LaunchedEffect(requestedResult, visibleResults, isLoading) {
        val target = requestedResult ?: return@LaunchedEffect
        val index = visibleResults.indexOfFirst { resultKey(it) == target.key }
        if (index == -1) {
            if (!isLoading) focusKeyboard()
            return@LaunchedEffect
        }
        if (target.restoreViewport) {
            val first = visibleResults.indexOfFirst { resultKey(it) == focusState.firstVisibleKey }
                .takeIf { it >= 0 } ?: (focusState.firstVisibleIndex - start).coerceIn(0, visibleResults.lastIndex)
            listState.scrollToItem(first, focusState.firstVisibleOffset)
        }
        val layout = listState.layoutInfo
        if (layout.visibleItemsInfo.none { it.key == target.key }) {
            val lastVisible = layout.visibleItemsInfo.lastOrNull()
            val offset = if (lastVisible != null && index == lastVisible.index + 1) {
                (lastVisible.size - layout.viewportSize.width).coerceAtMost(0)
            } else {
                0
            }
            listState.scrollToItem(index, offset)
        }
        snapshotFlow { resultFocus[target.key] }.filterNotNull().first().requestFocus()
        requestedResult = null
    }

    LaunchedEffect(visibleResults) {
        if (requestedResult == null && focusState.area == SearchFocusArea.Results &&
            visibleResults.none { resultKey(it) == focusState.resultKey }
        ) {
            focusKeyboard()
        }
    }

    var input by remember(query) { mutableStateOf(query) }
    fun changeQuery(text: String) {
        if (input == text) return
        input = text
        focusState.firstVisibleIndex = 0
        focusState.firstVisibleOffset = 0
        focusState.firstVisibleKey = null
        onQueryChange(text)
    }
    fun eraseLastCharacter() {
        if (input.isNotEmpty()) changeQuery(input.substring(0, input.offsetByCodePoints(input.length, -1)))
    }
    val onKey: (String) -> Unit = { key ->
        when (key) {
            SPACE -> changeQuery("$input ")
            ERASE -> eraseLastCharacter()
            CLEAR -> changeQuery("")
            else -> changeQuery(input + key.lowercase())
        }
    }

    BackHandler {
        if (contextualTabs == null && kind != CatalogSearchKind.Movies &&
            focusState.area == SearchFocusArea.Results
        ) focusKeyboard()
        else onBack()
    }

    BoxWithConstraints(
        modifier.fillMaxSize().background(CatalogBackground).onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            if (event.key in directionKeys || event.key == Key.DirectionCenter || event.key == Key.Enter) {
                pendingPage = null
                if (requestedResult?.restoreViewport == true) requestedResult = null
            }
            if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return@onPreviewKeyEvent false
            if (event.key == Key.Backspace) {
                focusKeyboard()
                eraseLastCharacter()
                return@onPreviewKeyEvent true
            }
            val codePoint = event.nativeKeyEvent.unicodeChar
            if (!Character.isValidCodePoint(codePoint) || Character.isISOControl(codePoint)) {
                return@onPreviewKeyEvent false
            }
            focusKeyboard()
            changeQuery(input + String(Character.toChars(codePoint)))
            true
        },
    ) {
        val unit = maxWidth / 1920
        val height = maxHeight
        val selected = if (focusState.area == SearchFocusArea.Results) {
            visibleResults.firstOrNull { resultKey(it) == focusState.resultKey }
        } else null
        val item = selected?.let(resultRow)
        val artwork = if (selected != null) preview(selected) else null
        MovieCatalogPanorama(artwork?.panorama)
        if (hasQuery) {
            val shade = if (artwork?.panorama == null) Color.Black.copy(alpha = .48f) else Color.Transparent
            Box(
                Modifier.matchParentSize().background(shade).background(
                    Brush.verticalGradient(.28f to Color.Transparent, .78f to Obsidian),
                ),
            )
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = unit * 108).padding(top = height * .055f),
        ) {
            PopcornBrand(Modifier.align(Alignment.CenterStart).width(unit * 246))
            Row(
                modifier = Modifier.align(Alignment.Center)
                    .background(SurfaceLow.copy(alpha = .82f), RectangleShape)
                    .border(1.dp, CinemaStyle.Outline, RectangleShape).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (contextualTabs == null) {
                    CatalogSearchKind.entries.forEachIndexed { i, tab ->
                        TvTab(
                            label = tab.title,
                            selected = kind == tab,
                            onClick = { if (tab == kind) focusKeyboard() else onKindSelected(tab) },
                            modifier = Modifier.widthIn(min = unit * 168).focusRequester(tabs.getValue(tab))
                                .focusProperties {
                                    up = FocusRequester.Cancel
                                    down = keyboardFocus.getValue(focusState.keyboardKey)
                                    left = CatalogSearchKind.entries.getOrNull(i - 1)?.let(tabs::getValue) ?: FocusRequester.Cancel
                                    right = CatalogSearchKind.entries.getOrNull(i + 1)?.let(tabs::getValue) ?: backFocus
                                }
                                .onFocusChanged { if (it.isFocused) focusState.area = SearchFocusArea.Tabs },
                        )
                    }
                } else {
                    contextualTabs.forEachIndexed { index, tab ->
                        val active = tab.scope == selectedScope
                        SearchFocusButton(
                            onClick = {
                                if (active) focusKeyboard() else onScopeSelected(tab.scope)
                            },
                            modifier = Modifier.widthIn(min = unit * 168)
                                .height(unit * 51)
                                .focusRequester(scopeTabs.getValue(tab.scope))
                                .focusProperties {
                                    up = FocusRequester.Cancel
                                    down = keyboardFocus.getValue(focusState.keyboardKey)
                                    left = contextualTabs.getOrNull(index - 1)?.scope?.let(scopeTabs::getValue)
                                        ?: FocusRequester.Cancel
                                    right = contextualTabs.getOrNull(index + 1)?.scope?.let(scopeTabs::getValue) ?: backFocus
                                }
                                .onFocusChanged { if (it.isFocused) focusState.area = SearchFocusArea.Tabs }
                                .semantics { this.selected = active },
                        ) { focused ->
                            val count = tab.count?.let { " · $it" }.orEmpty()
                            Text(
                                tab.scope.label + count, Modifier.padding(horizontal = 12.dp),
                                color = when {
                                    focused -> FocusText
                                    active -> CinemaFocus
                                    else -> TextSecondary
                                },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            MovieAction(
                label = "Retour",
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterEnd)
                    .background(SurfaceLow.copy(alpha = .72f), CircleShape)
                    .border(1.dp, CinemaStyle.Outline, CircleShape)
                    .padding(end = 14.dp).focusRequester(backFocus)
                    .focusProperties {
                        up = FocusRequester.Cancel
                        down = keyboardFocus.getValue(focusState.keyboardKey)
                        left = currentTab
                        right = FocusRequester.Cancel
                    }
                    .onFocusChanged { if (it.isFocused) focusState.area = SearchFocusArea.Back },
            )
        }
        Column(
            Modifier.padding(start = unit * 108, top = height * .209f).width(unit * 644),
        ) {
            Row(Modifier.fillMaxWidth().height(height * .101f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Recherche", style = MaterialTheme.typography.displayMedium, color = TextPrimary,
                    maxLines = 1, modifier = Modifier.semantics { heading() }.padding(end = 10.dp),
                )
                if (contextualTabs != null) {
                    if (scopeLabel.isNotBlank()) SearchScopeBadge(scopeLabel)
                } else if (onExpandScope != null) {
                    val scope = scopeLabel.takeIf(String::isNotBlank)?.let { catalogMenuLabel(it).scopeTitle }
                    val language = languageLabel?.takeIf(String::isNotBlank)?.let(::mediaLanguageLabel)
                    val filter = listOfNotNull(scope, language).joinToString(" · ")
                    if (filter.isNotEmpty()) SearchScopeBadge(filter)
                }
            }
            CatalogSearchKeyboard(
                query = input,
                placeholder = if (selectedScope == ContextualSearchScope.Everywhere) "Titre ou chaîne" else kind.placeholder,
                requesters = keyboardFocus,
                backFocus = currentTab,
                below = expandFocus.takeIf { canExpand || canRetry },
                onFocused = { key ->
                    focusState.area = SearchFocusArea.Keyboard
                    focusState.keyboardKey = key
                },
                onRightEdge = ::enterResults,
                onKey = onKey,
                modifier = Modifier.fillMaxWidth().height(height * .594f),
            )
        }
        val x = unit * 868
        val width = unit * 922
        if (visibleResults.isNotEmpty()) {
            val count = navigation?.total ?: visibleResults.size
            val countLabel = when {
                navigation?.failed == true -> "Page indisponible · Réessaie avec la flèche"
                canRetry -> "Résultats partiels · $count"
                isApproximate -> if (count == 1) "1 résultat proche" else "$count résultats proches"
                contextualTabs != null -> if (count == 1) "1 résultat" else "$count résultats"
                count == 1 -> "1 " + kind.title.lowercase().dropLast(1)
                else -> "$count " + kind.title.lowercase()
            }
            Column(
                Modifier.padding(start = x, top = height * .182f).width(width).height(height * .277f),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Text(
                    countLabel, style = if (item == null) MaterialTheme.typography.displayLarge else MaterialTheme.typography.titleLarge,
                    color = if (item == null) TextPrimary else TextSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (item != null) {
                    Text(
                        item.title, style = CinemaStyle.Title, color = TextPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                    )
                    val details = artwork?.details
                    val metadata = buildList {
                        addAll(item.versionLabels)
                        val itemKind = item.kind ?: kind
                        if (contextualTabs != null) add(itemKind.title)
                        if (itemKind == CatalogSearchKind.Live) addAll(item.metadata)
                        else {
                            addAll(listOfNotNull(
                                catalogReleaseYear(details?.releaseDate) ?: item.metadata.firstOrNull { it == catalogReleaseYear(it) },
                                details?.genre ?: item.metadata.firstOrNull { it != catalogReleaseYear(it) },
                                details?.duration,
                            ))
                        }
                    }.filter(String::isNotBlank).distinct().joinToString("   ·   ")
                    if (metadata.isNotBlank()) {
                        Text(
                            metadata, style = MaterialTheme.typography.titleLarge, color = TextPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (item == null) {
                        Text(
                            "→", Modifier.border(1.dp, CinemaFocus, RoundedCornerShape(5.dp)).padding(horizontal = 7.dp),
                            color = CinemaFocus, style = MaterialTheme.typography.titleLarge,
                        )
                        Text("Voir les résultats", color = CinemaFocus, style = MaterialTheme.typography.titleMedium)
                    } else {
                        val itemKind = item.kind ?: kind
                        MovieOpenHint(item.actionLabel ?: if (itemKind == CatalogSearchKind.Live) "Regarder" else "Ouvrir la fiche")
                    }
                }
            }
            LazyRow(
                state = listState,
                modifier = Modifier.padding(start = x - unit * 10, top = height * .494f).width(width + unit * 20),
                horizontalArrangement = Arrangement.spacedBy(unit * 24),
            ) {
                itemsIndexed(visibleResults, key = { _, item -> resultKey(item) }) { index, result ->
                    val key = resultKey(result)
                    val requester = remember { FocusRequester() }
                    DisposableEffect(key, requester) {
                        resultFocus[key] = requester
                        onDispose { resultFocus.remove(key) }
                    }
                    val row = resultRow(result)
                    SearchPoster(
                        unit = unit,
                        kind = row.kind ?: kind,
                        result = row,
                        cardRevision = row.cardRevision ?: cardRevision,
                        onClick = click@{
                            // OK may arrive before a newly requested row has been composed.
                            val pending = requestedResult?.takeUnless { it.restoreViewport }
                            val selected = if (pending == null) result else {
                                visibleResults.firstOrNull { resultKey(it) == pending.key } ?: return@click
                            }
                            focusState.area = SearchFocusArea.Results
                            focusState.resultKey = resultKey(selected)
                            focusState.firstVisibleKey = visibleResults.getOrNull(listState.firstVisibleItemIndex)?.let(resultKey)
                            focusState.firstVisibleIndex = start + listState.firstVisibleItemIndex
                            focusState.firstVisibleOffset = listState.firstVisibleItemScrollOffset
                            onResultSelected(selected)
                        },
                        modifier = Modifier.focusRequester(requester)
                            .focusProperties {
                                left = keyboardFocus.getValue(focusState.keyboardKey)
                                right = FocusRequester.Cancel
                                up = currentTab
                                down = if (canExpand || canRetry) expandFocus else FocusRequester.Cancel
                            }
                            .onFocusChanged {
                                if (it.isFocused) {
                                    focusState.area = SearchFocusArea.Results
                                    focusState.resultKey = key
                                    navigation?.select(index, 0)
                                }
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val current = requestedResult?.key?.let { pending ->
                                    visibleResults.indexOfFirst { resultKey(it) == pending }.takeIf { it >= 0 }
                                } ?: index
                                when (event.key) {
                                    Key.DirectionLeft -> {
                                        if (current > 0) focusResult(visibleResults[current - 1])
                                        else if (navigation?.previous == true) {
                                            pendingPage = Triple(navigation, resultKey(visibleResults[current]), -1)
                                            navigation.select(current, -1)
                                        } else focusKeyboard()
                                        true
                                    }
                                    Key.DirectionRight -> {
                                        val next = visibleResults.getOrNull(current + 1)
                                        if (next != null) focusResult(next)
                                        else if (navigation?.next == true) {
                                            pendingPage = Triple(navigation, resultKey(visibleResults[current]), 1)
                                            navigation.select(current, 1)
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            },
                    )
                }
            }
        } else if (hasQuery) {
            Column(Modifier.padding(start = x, top = height * .3f).width(width)) {
                SearchEmptyResults(
                    kind, query, isLoading, canExpand, catalogReadFailed,
                    onlyMyList = scopeLabel == "Ma liste" && languageLabel.isNullOrBlank(),
                    contextual = contextualTabs != null,
                )
            }
        }
        if (canExpand || canRetry) {
            MovieAction(
                label = if (canRetry) "Réessayer" else expandLabel ?: "Chercher dans ${kind.everything.lowercase()}",
                icon = if (canRetry) Icons.Rounded.Refresh else Icons.Rounded.Search,
                onClick = {
                    focusKeyboard()
                    if (canRetry) onRetry() else onExpandScope?.invoke()
                },
                modifier = Modifier.padding(start = unit * 108, top = height * .917f)
                    .focusRequester(expandFocus)
                    .focusProperties {
                        left = keyboardFocus.getValue(focusState.keyboardKey)
                        right = FocusRequester.Cancel
                        up = keyboardFocus.getValue(focusState.keyboardKey)
                        down = FocusRequester.Cancel
                    }
                    .onFocusChanged { if (it.isFocused) focusState.area = SearchFocusArea.Expand },
            )
        }
    }
}


@Composable
private fun CatalogSearchKeyboard(
    query: String,
    placeholder: String,
    requesters: Map<String, FocusRequester>,
    backFocus: FocusRequester,
    below: FocusRequester?,
    onFocused: (String) -> Unit,
    onRightEdge: () -> Unit,
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        val queryShape = RoundedCornerShape(13.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.fillMaxWidth().weight(96f)
                .background(CinemaStyle.Glass, queryShape).border(1.dp, CinemaStyle.Outline, queryShape)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Icon(Icons.Rounded.Search, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
            Text(
                if (query.isEmpty()) "│$placeholder" else "$query│",
                color = if (query.isEmpty()) TextSecondary else TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        Box(Modifier.weight(39f))
        Column(Modifier.weight(506f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((rowIndex, keys) in searchKeyboardRows.withIndex()) {
                val actions = rowIndex == searchKeyboardRows.lastIndex
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                    for ((column, key) in keys.withIndex()) {
                        val label = when (key) {
                            SPACE -> "Espace"
                            ERASE -> "⌫"
                            CLEAR -> "Tout effacer"
                            else -> key
                        }
                        val weight = when (key) {
                            SPACE -> 4f
                            CLEAR -> 3f
                            else -> 1f
                        }
                        SearchFocusButton(
                            onClick = { onKey(key) },
                            modifier = Modifier.weight(weight).focusRequester(requesters.getValue(key))
                                .focusProperties {
                                    left = keys.getOrNull(column - 1)?.let(requesters::getValue) ?: FocusRequester.Cancel
                                    right = keys.getOrNull(column + 1)?.let(requesters::getValue) ?: FocusRequester.Cancel
                                    up = if (rowIndex == 0) backFocus else {
                                        val upperColumn = if (actions) listOf(1, 4, 6)[column] else column
                                        requesters.getValue(searchKeyboardRows[rowIndex - 1][upperColumn])
                                    }
                                    down = when {
                                        actions -> below ?: FocusRequester.Cancel
                                        rowIndex == searchKeyboardRows.lastIndex - 1 -> {
                                            val action = when (column) {
                                                in 0..3 -> SPACE
                                                4 -> ERASE
                                                else -> CLEAR
                                            }
                                            requesters.getValue(action)
                                        }
                                        else -> requesters.getValue(searchKeyboardRows[rowIndex + 1][column])
                                    }
                                }
                                .onFocusChanged { if (it.isFocused) onFocused(key) }
                                .onPreviewKeyEvent { event ->
                                    val enter = column == keys.lastIndex && event.type == KeyEventType.KeyDown &&
                                        event.key == Key.DirectionRight
                                    if (enter) onRightEdge()
                                    enter
                                }
                                .fillMaxSize()
                                .semantics {
                                    if (key == ERASE) contentDescription = "Effacer le dernier caractère"
                                },
                        ) { focused ->
                            Text(
                                text = label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (focused) FocusText else TextPrimary,
                                style = if (actions) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                modifier = if (key == ERASE) Modifier.clearAndSetSemantics { } else Modifier,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchScopeBadge(label: String) {
    val shape = RoundedCornerShape(50)
    Text(
        label,
        modifier = Modifier.background(SurfaceHigh, shape).border(1.dp, OutlineGhost, shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SearchEmptyResults(
    kind: CatalogSearchKind,
    query: String,
    loading: Boolean,
    canExpand: Boolean,
    catalogReadFailed: Boolean,
    onlyMyList: Boolean,
    contextual: Boolean = false,
) {
    if (loading) {
        Text(
            "Recherche en cours…", style = MaterialTheme.typography.headlineSmall, color = TextSecondary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        return
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 20.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            if (catalogReadFailed) "Catalogue indisponible" else "Aucun résultat",
            style = MaterialTheme.typography.displaySmall,
            color = if (catalogReadFailed) Color(0xFFFFB4AB) else TextPrimary,
        )
        val term = "« ${query.trim()} »"
        val message = when {
            catalogReadFailed && contextual -> "Impossible de charger les résultats de cette recherche."
            catalogReadFailed -> "Impossible de charger les ${kind.title.lowercase()}."
            canExpand && onlyMyList -> "$term ne figure pas dans ta liste."
            canExpand -> "Aucune correspondance pour $term dans cette sélection."
            else -> "Essaie une autre orthographe ou un nom plus court."
        }
        Text(
            message, style = MaterialTheme.typography.titleLarge, color = TextSecondary,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SearchPoster(
    kind: CatalogSearchKind,
    result: CatalogSearchResult,
    cardRevision: Long?,
    unit: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mediaKind = when (kind) {
        CatalogSearchKind.Live -> null
        CatalogSearchKind.Movies -> MediaKind.Movies
        CatalogSearchKind.Series -> MediaKind.Series
    }
    val loaded = mediaKind?.let {
        rememberLoadedMediaCard(it, result.key.substringAfterLast(':').toIntOrNull(), cardRevision).item
    }
    var focused by remember { mutableStateOf(false) }
    val ring = unit * 10
    val shape = RectangleShape
    val height = if (mediaKind == null) unit * 174 else unit * 417
    Column(
        modifier.width(unit * 298).onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = null, indication = null, role = Role.Button,
                onClickLabel = result.actionLabel ?: if (mediaKind == null) "Regarder" else "Ouvrir la fiche",
                onClick = onClick,
            ),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .border(unit * 5, if (focused) CinemaFocus.copy(alpha = .25f) else Color.Transparent, shape)
                .padding(unit * 3)
                .border(1.dp, if (focused) CinemaFocus else Color.Transparent, shape)
                .padding(ring - unit * 3).height(height).clip(shape).background(SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (mediaKind == null) {
                ChannelLogo(
                    name = result.title, imageUrl = result.imageUrl, sources = result.channelSources,
                    modifier = Modifier.fillMaxSize().clearAndSetSemantics { },
                    framed = false, contentPadding = 12.dp,
                )
            } else {
                var failed by remember(result.imageUrl, loaded?.posterUrl) { mutableStateOf(false) }
                val poster = loaded?.posterUrl ?: result.imageUrl
                if (failed || poster.isNullOrBlank()) {
                    PopcornBrand(Modifier.fillMaxWidth(.66f).clearAndSetSemantics { })
                } else {
                    AsyncImage(
                        model = poster, contentDescription = null, onError = { failed = true },
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        val year = catalogReleaseYear(loaded?.releaseDate) ?: result.metadata.firstOrNull { it == catalogReleaseYear(it) }
        val label = if (kind == CatalogSearchKind.Movies && year != null &&
            !result.title.endsWith(year) && !result.title.endsWith("($year)")
        ) "${result.title} ($year)" else result.title
        Text(
            label, Modifier.padding(horizontal = ring), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium, color = if (focused) CinemaFocus else TextPrimary,
        )
        if (result.versionLabels.isNotEmpty() || (result.resumePositionMillis ?: 0L) > 0L) {
            val edition = if (kind == CatalogSearchKind.Movies) result.movieVersionLine(null)
                else result.versionLabels.joinToString(" · ")
            Text(
                edition, Modifier.padding(horizontal = ring), style = MaterialTheme.typography.labelLarge,
                color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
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

@Composable
private fun SearchFocusButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RectangleShape
    val background = if (focused) CinemaFocus else SurfaceHigh
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .clip(shape).background(background)
            .border(if (focused) 2.5.dp else 1.dp, if (focused) CinemaFocus else OutlineGhost, shape)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        content(focused)
    }
}
