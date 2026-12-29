package com.popcorn.live.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density

/** A 1280-unit TV canvas that follows window size and user text scaling. */
@Composable
internal fun TvCanvas(content: @Composable () -> Unit) {
    val width = LocalWindowInfo.current.containerSize.width
    val current = LocalDensity.current
    val density = if (width > 0) Density(width / 1280f, current.fontScale) else current
    CompositionLocalProvider(LocalDensity provides density, content = content)
}
