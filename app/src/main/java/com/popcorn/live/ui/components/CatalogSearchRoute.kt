package com.popcorn.live.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.SearchCatalogResult
import kotlinx.coroutines.flow.Flow

internal data class CatalogSearchAction(
    val focus: FocusRequester,
    val restoreFocus: Boolean,
    val onFocusRestored: () -> Unit,
    val open: () -> Unit,
)

internal val LocalCatalogSearch = staticCompositionLocalOf<CatalogSearchAction?> { null }

@Composable
internal fun <T> CatalogSearchRoute(
    kind: CatalogSearchKind,
    query: String,
    scopeLabel: String,
    language: String?,
    canExpand: Boolean,
    results: Flow<SearchCatalogResult<T>>,
    loadingCatalog: Boolean,
    focusState: CatalogSearchFocusState,
    itemKey: (T) -> String,
    itemRow: (T) -> CatalogSearchResult,
    onQueryChange: (String) -> Unit,
    onExpand: () -> Unit,
    onItemSelected: (T, List<T>) -> Unit,
    onBack: () -> Unit,
    catalogReadFailed: Boolean = false,
    cardRevision: Long? = null,
) {
    val snapshot = key(results) { results.collectAsStateWithLifecycle(initialValue = null) }.value
    val items = snapshot?.items.orEmpty()
    CatalogSearchScreen(
        kind = kind,
        query = query,
        scopeLabel = scopeLabel,
        results = items,
        resultKey = itemKey,
        resultRow = itemRow,
        cardRevision = cardRevision,
        onQueryChange = onQueryChange,
        onResultSelected = { onItemSelected(it, items) },
        onBack = onBack,
        onExpandScope = onExpand.takeIf { canExpand && !catalogReadFailed },
        languageLabel = language,
        isLoading = query.isNotBlank() && !catalogReadFailed && (snapshot == null || loadingCatalog),
        catalogReadFailed = catalogReadFailed,
        focusState = focusState,
        isApproximate = snapshot?.isApproximate == true,
    )
}
