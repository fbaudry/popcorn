package com.popcorn.live.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.rememberLoadedMediaCard
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

enum class CatalogSearchKind(internal val title: String, internal val placeholder: String, internal val everything: String) {
    Live("Rechercher une chaîne", "Nom de la chaîne", "Toutes les chaînes"),
    Movies("Rechercher un film", "Titre du film", "Tous les films"),
    Series("Rechercher une série", "Titre de la série", "Toutes les séries"),
}

data class CatalogSearchResult(
    val key: String,
    val title: String,
    val imageUrl: String? = null,
    val metadata: List<String> = emptyList(),
)

internal enum class SearchFocusArea { Keyboard, Results, Expand, Back }

class CatalogSearchFocusState internal constructor() {
    internal var area by mutableStateOf(SearchFocusArea.Keyboard)
    internal var keyboardKey by mutableStateOf("A")
    internal var resultKey by mutableStateOf<String?>(null)
    internal var firstVisibleIndex = 0
    internal var firstVisibleOffset = 0

    fun reset() {
        area = SearchFocusArea.Keyboard
        keyboardKey = "A"
        resultKey = null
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
            "index" to it.firstVisibleIndex,
            "offset" to it.firstVisibleOffset,
        )
    },
    restore = { saved ->
        CatalogSearchFocusState().apply {
            area = SearchFocusArea.valueOf(saved.getValue("area") as String)
            keyboardKey = saved.getValue("keyboard") as String
            resultKey = saved["result"] as String?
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
@OptIn(ExperimentalLayoutApi::class)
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
    onBack: () -> Unit,
    onExpandScope: (() -> Unit)? = null,
    languageLabel: String? = null,
    isLoading: Boolean = false,
    focusState: CatalogSearchFocusState = rememberCatalogSearchFocusState(),
    modifier: Modifier = Modifier,
    isApproximate: Boolean = false,
    catalogReadFailed: Boolean = false,
) {
    val hasQuery = remember(query) { !CatalogSearchQuery(query).isBlank }
    val visibleResults = if (hasQuery && !isLoading) results else emptyList()
    val canExpand = hasQuery && onExpandScope != null
    val keyboardFocus = remember { searchKeyboardRows.flatten().associateWith { FocusRequester() } }
    val backFocus = remember { FocusRequester() }
    val expandFocus = remember { FocusRequester() }
    val resultFocus = remember { mutableStateMapOf<String, FocusRequester>() }
    val listState = rememberLazyListState(focusState.firstVisibleIndex, focusState.firstVisibleOffset)
    val initialArea = remember { focusState.area }
    val initialResultKey = remember { focusState.resultKey.takeIf { initialArea == SearchFocusArea.Results } }
    var requestedResult by remember {
        mutableStateOf(initialResultKey?.let { SearchResultFocus(it, restoreViewport = true) })
    }

    fun focusKeyboard() {
        requestedResult = null
        keyboardFocus.getValue(focusState.keyboardKey).requestFocus()
    }

    fun focusResult(result: T) {
        val key = resultKey(result)
        if (resultFocus[key]?.requestFocus(FocusDirection.Enter) != true) {
            requestedResult = SearchResultFocus(key)
        }
    }

    fun enterResults() {
        val firstResult = visibleResults.firstOrNull()
        if (firstResult != null) focusResult(firstResult)
        else if (canExpand) expandFocus.requestFocus()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        when (initialArea) {
            SearchFocusArea.Back -> backFocus.requestFocus()
            SearchFocusArea.Expand -> if (canExpand) expandFocus.requestFocus() else focusKeyboard()
            SearchFocusArea.Keyboard -> focusKeyboard()
            SearchFocusArea.Results -> {
                if (initialResultKey == null || (isLoading && requestedResult != null)) {
                    keyboardFocus.getValue(focusState.keyboardKey).requestFocus()
                }
            }
        }
    }

    LaunchedEffect(requestedResult, visibleResults, isLoading) {
        val target = requestedResult ?: return@LaunchedEffect
        val index = visibleResults.indexOfFirst { resultKey(it) == target.key }
        if (index == -1) {
            if (!isLoading) focusKeyboard()
            return@LaunchedEffect
        }
        if (target.restoreViewport) {
            val first = focusState.firstVisibleIndex.coerceIn(0, visibleResults.lastIndex)
            listState.scrollToItem(first, focusState.firstVisibleOffset)
        }
        val layout = listState.layoutInfo
        if (layout.visibleItemsInfo.none { it.key == target.key }) {
            val lastVisible = layout.visibleItemsInfo.lastOrNull()
            val offset = if (lastVisible != null && index == lastVisible.index + 1) {
                (lastVisible.size - layout.viewportSize.height).coerceAtMost(0)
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

    BackHandler(onBack = onBack)

    BoxWithConstraints(
        modifier.fillMaxSize().background(CatalogBackground).onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            if (requestedResult?.restoreViewport == true && event.key in directionKeys) {
                requestedResult = null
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
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = maxWidth * .053f, vertical = maxHeight * .058f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TvActionButton(
                    "Retour",
                    onBack,
                    modifier = Modifier.focusRequester(backFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = keyboardFocus.getValue(focusState.keyboardKey)
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        }
                        .onFocusChanged { if (it.isFocused) focusState.area = SearchFocusArea.Back }
                        .onPreviewKeyEvent { event ->
                            val enter = event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight
                            if (enter) enterResults()
                            enter
                        },
                )
                Text(
                    kind.title,
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPrimary,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(OutlineGhost))
            Row(
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                CatalogSearchKeyboard(
                    query = input,
                    placeholder = kind.placeholder,
                    requesters = keyboardFocus,
                    backFocus = backFocus,
                    onFocused = { key ->
                        focusState.area = SearchFocusArea.Keyboard
                        focusState.keyboardKey = key
                    },
                    onRightEdge = ::enterResults,
                    onKey = onKey,
                    modifier = Modifier.weight(1.08f),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f).padding(top = 5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Résultats",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            modifier = Modifier.semantics { heading() },
                        )
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SearchScopeBadge(scopeLabel.ifBlank { kind.everything })
                            languageLabel?.takeIf(String::isNotBlank)?.let { SearchScopeBadge(it) }
                        }
                    }
                    if (visibleResults.isNotEmpty()) {
                        val count = visibleResults.size
                        val matchLabel = when {
                            isApproximate && count == 1 -> "résultat proche"
                            isApproximate -> "résultats proches"
                            count == 1 -> "résultat"
                            else -> "résultats"
                        }
                        Text(
                            "$count $matchLabel",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            itemsIndexed(visibleResults, key = { _, item -> resultKey(item) }) { index, result ->
                                val key = resultKey(result)
                                val requester = remember { FocusRequester() }
                                DisposableEffect(key, requester) {
                                    resultFocus[key] = requester
                                    onDispose { resultFocus.remove(key) }
                                }
                                SearchResultRow(
                                    kind = kind,
                                    result = resultRow(result),
                                    cardRevision = cardRevision,
                                    onClick = {
                                        focusState.area = SearchFocusArea.Results
                                        focusState.resultKey = key
                                        focusState.firstVisibleIndex = listState.firstVisibleItemIndex
                                        focusState.firstVisibleOffset = listState.firstVisibleItemScrollOffset
                                        onResultSelected(result)
                                    },
                                    modifier = Modifier.focusRequester(requester)
                                        .focusProperties {
                                            left = keyboardFocus.getValue(focusState.keyboardKey)
                                            right = FocusRequester.Cancel
                                            up = FocusRequester.Cancel
                                            down = FocusRequester.Cancel
                                        }
                                        .onFocusChanged {
                                            if (it.isFocused) {
                                                focusState.area = SearchFocusArea.Results
                                                focusState.resultKey = key
                                            }
                                        }
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (event.key) {
                                                Key.DirectionUp -> {
                                                    if (index == 0) backFocus.requestFocus()
                                                    else focusResult(visibleResults[index - 1])
                                                    true
                                                }
                                                Key.DirectionDown -> {
                                                    val next = visibleResults.getOrNull(index + 1)
                                                    if (next != null) focusResult(next)
                                                    else if (canExpand) expandFocus.requestFocus()
                                                    true
                                                }
                                                else -> false
                                            }
                                        },
                                )
                            }
                        }
                    } else {
                        SearchEmptyResults(query, hasQuery, isLoading, canExpand, catalogReadFailed)
                    }
                    if (canExpand) {
                        TvActionButton(
                            label = kind.everything,
                            onClick = {
                                focusKeyboard()
                                onExpandScope()
                            },
                            modifier = Modifier.focusRequester(expandFocus)
                                .focusProperties {
                                    left = keyboardFocus.getValue(focusState.keyboardKey)
                                    right = FocusRequester.Cancel
                                    up = FocusRequester.Cancel
                                    down = FocusRequester.Cancel
                                }
                                .onFocusChanged { if (it.isFocused) focusState.area = SearchFocusArea.Expand }
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown || event.key != Key.DirectionUp) {
                                        return@onPreviewKeyEvent false
                                    }
                                    val last = visibleResults.lastOrNull()
                                    if (last == null) backFocus.requestFocus() else focusResult(last)
                                    true
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSearchKeyboard(
    query: String,
    placeholder: String,
    requesters: Map<String, FocusRequester>,
    backFocus: FocusRequester,
    onFocused: (String) -> Unit,
    onRightEdge: () -> Unit,
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(13.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.background(SurfaceLow, shape).border(1.dp, OutlineGhost, shape)
            .verticalScroll(rememberScrollState()).padding(14.dp),
    ) {
        val queryShape = RoundedCornerShape(8.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .background(Obsidian, queryShape).border(1.dp, OutlineGhost, queryShape)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Icon(Icons.Rounded.Search, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
            Text(
                query.ifEmpty { placeholder },
                color = if (query.isEmpty()) TextSecondary else TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((rowIndex, keys) in searchKeyboardRows.withIndex()) {
                val actions = rowIndex == searchKeyboardRows.lastIndex
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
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
                            fillFocused = true,
                            modifier = Modifier.weight(weight).focusRequester(requesters.getValue(key))
                                .focusProperties {
                                    left = keys.getOrNull(column - 1)?.let(requesters::getValue) ?: FocusRequester.Cancel
                                    right = keys.getOrNull(column + 1)?.let(requesters::getValue) ?: FocusRequester.Cancel
                                    up = if (rowIndex == 0) backFocus else {
                                        val upperColumn = if (actions) listOf(1, 4, 6)[column] else column
                                        requesters.getValue(searchKeyboardRows[rowIndex - 1][upperColumn])
                                    }
                                    down = when {
                                        actions -> FocusRequester.Cancel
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
                                .heightIn(min = if (actions) 39.dp else 42.dp)
                                .semantics {
                                    if (key == ERASE) contentDescription = "Effacer le dernier caractère"
                                },
                        ) { focused ->
                            Text(
                                text = label,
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
    val shape = RoundedCornerShape(6.dp)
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
    query: String,
    hasQuery: Boolean,
    loading: Boolean,
    canExpand: Boolean,
    catalogReadFailed: Boolean,
) {
    val shape = RoundedCornerShape(9.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxWidth().background(SurfaceLow, shape).border(1.dp, OutlineGhost, shape)
            .padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        when {
            !hasQuery -> Text(
                "Saisis un nom pour afficher les résultats.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            loading -> Text(
                "Recherche en cours…",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            catalogReadFailed -> Text(
                "Catalogue indisponible. Reviens au catalogue pour réessayer.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            else -> {
                Text(
                    "Aucun résultat pour « ${query.trim()} »",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (canExpand) "Élargis la recherche ou modifie ta saisie." else "Essaie un nom plus court.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    kind: CatalogSearchKind,
    result: CatalogSearchResult,
    cardRevision: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mediaKind = when (kind) {
        CatalogSearchKind.Live -> null
        CatalogSearchKind.Movies -> MediaKind.Movies
        CatalogSearchKind.Series -> MediaKind.Series
    }
    val loaded = mediaKind?.let { rememberLoadedMediaCard(it, result.key.toIntOrNull(), cardRevision).item }
    val shownMetadata = loaded?.let { item ->
        listOfNotNull(
            item.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) },
            item.genre?.takeIf(String::isNotBlank),
        ).ifEmpty { result.metadata }
    } ?: result.metadata
    SearchFocusButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        onClickLabel = if (kind == CatalogSearchKind.Live) "Regarder" else "Ouvrir la fiche",
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            val artwork = Modifier.size(width = 76.dp, height = 43.dp).clearAndSetSemantics { }
            if (kind == CatalogSearchKind.Live) {
                ChannelLogo(
                    name = result.title,
                    imageUrl = result.imageUrl,
                    modifier = artwork,
                    framed = false,
                    contentPadding = 4.dp,
                )
            } else {
                AsyncImage(
                    model = loaded?.posterUrl ?: result.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = artwork.clip(RoundedCornerShape(5.dp)).background(Obsidian),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    result.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = if (kind == CatalogSearchKind.Live) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val metadata = shownMetadata.filter(String::isNotBlank)
                if (metadata.isNotEmpty()) {
                    Text(
                        metadata.joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                if (kind == CatalogSearchKind.Live) "▶" else "›",
                style = MaterialTheme.typography.titleLarge,
                color = TextSecondary,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
    }
}

@Composable
private fun SearchFocusButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillFocused: Boolean = false,
    onClickLabel: String? = null,
    content: @Composable (Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(7.dp)
    val background = when {
        focused && fillFocused -> FocusSurface
        focused -> SurfaceHighest
        else -> SurfaceHigh
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .clip(shape).background(background)
            .border(if (focused) 2.dp else 1.dp, if (focused) FocusSurface else OutlineGhost, shape)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClickLabel = onClickLabel,
                onClick = onClick,
            ),
    ) {
        content(focused)
    }
}
