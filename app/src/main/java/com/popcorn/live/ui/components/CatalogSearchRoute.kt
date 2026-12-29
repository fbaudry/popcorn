package com.popcorn.live.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.popcorn.live.catalog.SearchCatalogResult
import com.popcorn.live.ui.media.MoviePreview
import kotlinx.coroutines.flow.Flow

internal data class CatalogSearchAction(
    val focus: FocusRequester,
    val restoreFocus: Boolean,
    val onFocusRestored: () -> Unit,
    val openScoped: ((CatalogSearchKind, String, String) -> Unit)? = null,
    val openWithShortcut: (() -> Unit)? = null,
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
    onKindSelected: (CatalogSearchKind) -> Unit,
    onRetry: () -> Unit,
    onItemSelected: (T) -> Unit,
    onBack: () -> Unit,
    catalogReadFailed: Boolean = false,
    cardRevision: Long? = null,
    preview: @Composable (T) -> MoviePreview? = { null },
) {
    val snapshot = key(results) { results.collectAsStateWithLifecycle(initialValue = null) }.value
    val items = snapshot?.items.orEmpty()
    val failed = catalogReadFailed || snapshot?.readFailed == true
    key(kind) {
        CatalogSearchScreen(
            kind = kind,
            query = query,
            scopeLabel = scopeLabel,
            results = items,
            navigation = snapshot?.navigation,
            resultKey = itemKey,
            resultRow = itemRow,
            preview = preview,
            cardRevision = cardRevision,
            onQueryChange = onQueryChange,
            onResultSelected = onItemSelected,
            onKindSelected = onKindSelected,
            onRetry = onRetry,
            onBack = onBack,
            onExpandScope = onExpand.takeIf { canExpand && !failed },
            languageLabel = language,
            isLoading = query.isNotBlank() && !failed && (snapshot == null || loadingCatalog),
            catalogReadFailed = failed,
            focusState = focusState,
            isApproximate = snapshot?.isApproximate == true,
        )
    }
}
