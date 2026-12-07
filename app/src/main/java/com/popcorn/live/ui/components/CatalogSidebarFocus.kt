package com.popcorn.live.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import com.popcorn.live.ui.navigation.CatalogMenuItem
import com.popcorn.live.ui.navigation.CatalogMenuItemType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun RestoreGridFocus(
    gridState: LazyGridState,
    targetIndex: Int,
    focusRequester: FocusRequester,
    onRestored: () -> Unit,
    requestKey: Int? = null,
) {
    // Media restores on composition entry. Live also requests focus after fullscreen playback.
    LaunchedEffect(requestKey, targetIndex.takeIf { requestKey != null }) {
        if (targetIndex < 0) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        if (gridState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
            gridState.scrollToItem(targetIndex)
            snapshotFlow { gridState.layoutInfo.visibleItemsInfo }.first { visible ->
                visible.any { it.index == targetIndex }
            }
        }
        repeat(4) {
            withFrameNanos { }
            if (runCatching { focusRequester.requestFocus() }.getOrDefault(false)) {
                onRestored()
                return@LaunchedEffect
            }
        }
    }
}

internal fun CoroutineScope.requestSelectedCatalogItemFocus(
    items: List<CatalogMenuItem>,
    selectedId: String,
    listState: LazyListState,
    requester: FocusRequester,
): Boolean {
    if (items.none { it.id == selectedId }) return false

    launch {
        val index = items.asSequence()
            .filter { it.type == CatalogMenuItemType.Category }
            .indexOfFirst { it.id == selectedId }
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.key == selectedId }) {
            listState.scrollToItem(index)
        }
        withFrameNanos { }
        requester.requestFocus()
    }
    return true
}

internal fun Modifier.exitLeftToCatalogSidebar(onExitLeft: () -> Boolean): Modifier =
    focusProperties {
        onExit = {
            if (requestedFocusDirection == FocusDirection.Left && onExitLeft()) cancelFocusChange()
        }
    }.focusGroup()
