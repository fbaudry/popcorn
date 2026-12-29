package com.popcorn.live.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.theme.TextSecondary

internal fun Modifier.catalogScrollIndicator(
    state: LazyListState,
    start: Int = 0,
    totalItems: Int? = null,
): Modifier = drawWithContent {
    drawContent()
    val indicator = state.scrollIndicatorState ?: return@drawWithContent
    val viewport = indicator.viewportSize
    val loaded = state.layoutInfo.totalItemsCount
    if (loaded == 0 || viewport <= 0 || indicator.scrollOffset < 0) return@drawWithContent
    val stride = (indicator.contentSize.toFloat() + state.layoutInfo.mainAxisItemSpacing) / loaded
    val total = indicator.contentSize + ((totalItems ?: loaded) - loaded) * stride
    val scroll = indicator.scrollOffset + start * stride
    if (total <= viewport) return@drawWithContent
    val width = 4.dp.toPx()
    val x = size.width - width
    val radius = CornerRadius(width / 2)
    drawRoundRect(Color.White.copy(alpha = .2f), Offset(x, 0f), Size(width, size.height), radius)
    val height = (size.height * viewport / total).coerceAtLeast(12.dp.toPx())
    val y = (size.height - height) * scroll.coerceAtMost(total - viewport) / (total - viewport)
    drawRoundRect(TextSecondary, Offset(x, y), Size(width, height), radius)
}
