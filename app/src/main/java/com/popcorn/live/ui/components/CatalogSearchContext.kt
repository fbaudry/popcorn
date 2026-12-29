package com.popcorn.live.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgramme
import com.popcorn.live.catalog.LiveProgrammeGuide
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.SearchCatalogResult
import com.popcorn.live.ui.media.mediaTitlePresentation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal enum class ContextualSearchScope(val label: String) {
    Filtered("Filtrés"),
    Section("Rubrique"),
    Everywhere("Partout"),
}

internal data class ContextualSearchTab(
    val scope: ContextualSearchScope,
    val count: Int?,
    val loading: Boolean = false,
    val name: String = scope.label,
) {
    val label: String get() = when {
        loading -> "$name · …"
        count != null -> "$name · $count"
        else -> name
    }
}

internal sealed interface ContextualSearchMatch {
    val key: String
    val title: String

    data class Media(val item: MediaItem) : ContextualSearchMatch {
        override val key = "${item.kind.storageKey}:${item.id}"
        override val title get() = mediaTitlePresentation(item.name, item.releaseDate).title
        val kind get() = if (item.kind == MediaKind.Movies) CatalogSearchKind.Movies else CatalogSearchKind.Series
    }

    data class Live(val channel: LiveChannel, val programme: LiveProgramme? = null) : ContextualSearchMatch {
        override val key = if (programme == null) "live:${channel.streamId}" else {
            "programme:${channel.streamId}:${programme.startAtMillis}:${programme.id}"
        }
        override val title get() = programme?.title ?: channel.name
    }
}

internal fun Flow<SearchCatalogResult<MediaItem>>.mediaSearchMatches(
    matches: ((MediaItem) -> Boolean)? = null,
    filtered: ((MediaItem) -> Boolean)? = null,
): Flow<SearchCatalogResult<ContextualSearchMatch>> = map { results ->
    val items = if (matches == null && filtered == null) results.items else results.items.filter {
        matches?.invoke(it) != false && filtered?.invoke(it) != false
    }
    SearchCatalogResult(items.map(ContextualSearchMatch::Media), results.isApproximate, readFailed = results.readFailed)
}

internal fun Flow<SearchCatalogResult<LiveChannel>>.liveSearchMatches(
    text: String,
    programmes: List<ContextualSearchMatch.Live> = emptyList(),
): Flow<SearchCatalogResult<ContextualSearchMatch>> = map { results ->
    val query = CatalogSearchQuery(text)
    val matchingProgrammes = programmes.filter { query.matches(it.title) }
    val matchingChannels = results.items.map { ContextualSearchMatch.Live(it) }
        .takeUnless { results.isApproximate && matchingProgrammes.isNotEmpty() }.orEmpty()
    SearchCatalogResult(
        matchingChannels + matchingProgrammes,
        isApproximate = results.isApproximate && matchingProgrammes.isEmpty(),
        readFailed = results.readFailed,
    )
}

internal fun programmeSearchEntries(
    channels: Iterable<LiveChannel>,
    guides: Map<Int, LiveProgrammeGuide>,
    now: Long,
): List<ContextualSearchMatch.Live> =
    channels.asSequence().distinctBy { it.streamId }.flatMap { channel ->
        val guide = guides[channel.streamId] ?: return@flatMap emptySequence()
        sequenceOf(guide.now(now), guide.next(now)).filterNotNull().map { ContextualSearchMatch.Live(channel, it) }
    }.toList()

internal fun mergeContextualSearchResults(
    text: String,
    sources: List<Flow<SearchCatalogResult<ContextualSearchMatch>>>,
): Flow<SearchCatalogResult<ContextualSearchMatch>> = flow {
    // Cancel superseded work when text is entered in quick succession.
    delay(120)
    emitAll(combine(sources) { mergeContextualMatches(text, it.asList()) })
}.flowOn(Dispatchers.Default)

internal fun mergeContextualMatches(
    text: String,
    results: List<SearchCatalogResult<ContextualSearchMatch>>,
): SearchCatalogResult<ContextualSearchMatch> {
    val exact = results.filter { !it.isApproximate }
    val selected = if (exact.any { it.items.isNotEmpty() }) exact else results
    val query = CatalogSearchQuery.normalize(text)
    val seen = mutableSetOf<String>()
    val matchesByRank = List(4) { mutableListOf<ContextualSearchMatch>() }
    for (result in selected) {
        for (item in result.items) {
            if (!seen.add(item.key)) continue
            val title = CatalogSearchQuery.normalize(item.title)
            val rank = when {
                title == query -> 0
                title.startsWith(query) -> 1
                " $query" in title -> 2
                else -> 3
            }
            matchesByRank[rank].add(item)
        }
    }
    val items = matchesByRank.flatten()
    return SearchCatalogResult(
        items,
        isApproximate = selected.any { it.isApproximate && it.items.isNotEmpty() },
        readFailed = results.any { it.readFailed },
    )
}

internal fun searchScopeName(
    scope: ContextualSearchScope,
    kind: CatalogSearchKind,
    label: String,
    liveOrigin: Boolean,
    mediaKindScope: Boolean,
) = when {
    scope == ContextualSearchScope.Section && mediaKindScope -> kind.title
    scope == ContextualSearchScope.Filtered && liveOrigin -> label
    scope == ContextualSearchScope.Section && liveOrigin -> "Direct"
    else -> scope.label
}

@Composable
internal fun ContextualCatalogSearchRoute(
    originKind: CatalogSearchKind,
    originLabel: String,
    query: String,
    scope: ContextualSearchScope,
    sources: Map<ContextualSearchScope, Flow<SearchCatalogResult<ContextualSearchMatch>>>,
    focusState: CatalogSearchFocusState,
    itemRow: (ContextualSearchMatch) -> CatalogSearchResult,
    onQueryChange: (String) -> Unit,
    onScopeSelected: (ContextualSearchScope) -> Unit,
    onRetry: () -> Unit,
    onItemSelected: (ContextualSearchMatch) -> Unit,
    onBack: () -> Unit,
    suggestions: Map<ContextualSearchScope, List<ContextualSearchMatch>> = emptyMap(),
    liveOrigin: Boolean = false,
    mediaKindScope: Boolean = false,
) {
    val snapshots = sources.mapValues { (id, source) ->
        key(query, id, source) { source.collectAsStateWithLifecycle(initialValue = null).value }
    }
    val activeScope = scope.takeIf(sources::containsKey) ?: ContextualSearchScope.Everywhere
    val snapshot = snapshots[activeScope]
    val nextScope = snapshots.keys.filter { it > activeScope }.firstOrNull { snapshots[it]?.items?.isNotEmpty() == true }

    val hasQuery = !CatalogSearchQuery(query).isBlank
    val tabs = snapshots.map { (id, result) ->
        ContextualSearchTab(
            scope = id,
            count = result?.items?.size?.takeIf { hasQuery && !result.readFailed },
            loading = hasQuery && result == null,
            name = searchScopeName(id, originKind, originLabel, liveOrigin, mediaKindScope),
        )
    }
    CatalogSearchScreen(
        kind = originKind,
        query = query,
        scopeLabel = if (activeScope == ContextualSearchScope.Everywhere) "Direct, films et séries" else originLabel,
        results = if (hasQuery) snapshot?.items.orEmpty() else suggestions[activeScope].orEmpty(),
        resultKey = ContextualSearchMatch::key,
        resultRow = itemRow,
        cardRevision = null,
        onQueryChange = onQueryChange,
        onResultSelected = onItemSelected,
        onKindSelected = {},
        onRetry = onRetry,
        onBack = onBack,
        onExpandScope = nextScope?.takeIf { hasQuery }?.let { { onScopeSelected(it) } },
        isLoading = hasQuery && snapshot == null,
        focusState = focusState,
        isApproximate = snapshot?.isApproximate == true,
        catalogReadFailed = snapshot?.readFailed == true,
        contextualTabs = tabs,
        selectedScope = activeScope,
        onScopeSelected = onScopeSelected,
        expandLabel = when (nextScope) {
            ContextualSearchScope.Section -> if (liveOrigin) "Voir les résultats du direct" else "Voir les résultats de la rubrique"
            ContextualSearchScope.Everywhere -> "Voir les résultats dans Popcorn"
            else -> null
        },
    )
}
