package com.popcorn.live.ui.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.first

@Composable
internal fun KeepSelectedCatalogCategoryVisible(
    listState: LazyListState,
    selectedId: String,
    selectedIndex: Int,
    railHasFocus: Boolean,
    leadingContentSize: Int = 0,
) {
    LaunchedEffect(listState, selectedId, selectedIndex, railHasFocus, leadingContentSize) {
        if (railHasFocus || selectedIndex < 0) return@LaunchedEffect

        // The labels disappear on collapse and may change the height of the rows.
        withFrameNanos { }
        val initialLayout = snapshotFlow { listState.layoutInfo }.first {
            it.totalItemsCount > selectedIndex && it.visibleItemsInfo.isNotEmpty()
        }
        val layout = if (initialLayout.visibleItemsInfo.any { it.key == selectedId }) {
            initialLayout
        } else {
            listState.scrollToItem(selectedIndex)
            listState.layoutInfo
        }
        val item = layout.visibleItemsInfo.firstOrNull { it.key == selectedId } ?: return@LaunchedEffect

        val delta = catalogCategoryScrollDelta(
            itemOffset = item.offset,
            itemSize = item.size,
            leadingContentSize = leadingContentSize,
            viewportStart = layout.viewportStartOffset,
            viewportEnd = layout.viewportEndOffset,
        )
        if (delta != 0) listState.scrollBy(delta.toFloat())
    }
}

internal fun catalogCategoryScrollDelta(
    itemOffset: Int,
    itemSize: Int,
    leadingContentSize: Int,
    viewportStart: Int,
    viewportEnd: Int,
): Int {
    val rowStart = itemOffset + leadingContentSize
    val rowEnd = itemOffset + itemSize
    return when {
        rowStart < viewportStart || rowEnd - rowStart > viewportEnd - viewportStart ->
            rowStart - viewportStart
        rowEnd > viewportEnd -> rowEnd - viewportEnd
        else -> 0
    }
}
