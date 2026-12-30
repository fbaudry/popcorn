package com.popcorn.live.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun rememberHomePreviewFrame(
    homeWindow: State<Rect?>,
    backgroundId: Int?,
    readyId: Int?,
    atHome: Boolean,
    inCollection: Boolean,
    awaitRelease: suspend () -> Unit = { delay(900) },
): Rect? {
    var retainedWindow by remember(backgroundId) { mutableStateOf<Rect?>(null) }
    LaunchedEffect(homeWindow, atHome, backgroundId, awaitRelease) {
        snapshotFlow { homeWindow.value?.takeIf { atHome } }.collectLatest { window ->
            if (window == null && retainedWindow != null) awaitRelease()
            retainedWindow = window
        }
    }
    // A masked, already playing surface keeps the same bounds during the slide. Reading
    // the raw window here would recompose every catalog page on the first moving frame.
    return remember(homeWindow, atHome, inCollection, backgroundId, readyId) {
        derivedStateOf {
            homeWindow.value?.takeIf { atHome } ?: retainedWindow?.takeIf {
                (atHome || inCollection) && readyId == backgroundId
            }
        }
    }.value
}
