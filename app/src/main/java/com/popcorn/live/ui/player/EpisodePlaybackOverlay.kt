package com.popcorn.live.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

data class EpisodeControls(
    val seriesTitle: String,
    val nextEpisodeTitle: String?,
    val nextEpisodeLabel: String?,
    val onNextEpisode: () -> Unit,
    val onReturnToSeries: () -> Unit,
)

@Composable
fun EpisodePlaybackEnd(
    controls: EpisodeControls,
    modifier: Modifier = Modifier,
) {
    var seconds by remember { mutableIntStateOf(10) }
    val focus = remember { FocusRequester() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val playNext by rememberUpdatedState(controls.onNextEpisode)
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focus.requestFocus()
    }
    LaunchedEffect(lifecycleOwner, controls.nextEpisodeLabel) {
        if (controls.nextEpisodeLabel != null) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (seconds > 0) {
                    delay(1_000)
                    seconds--
                }
                playNext()
            }
        }
    }
    val next = controls.nextEpisodeLabel
    Column(modifier.playerScrim(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (next != null) {
            PlayerHeading("${controls.seriesTitle} · $next", controls.nextEpisodeTitle ?: "Épisode suivant")
        } else {
            PlayerHeading(controls.seriesTitle, "Épisode terminé")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if (next != null) {
                PlayerCommand("Lire dans $seconds s", controls.onNextEpisode, Modifier.focusRequester(focus), showText = true) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(24.dp), tint = it)
                }
            }
            PlayerCommand(
                "Retour à la série", controls.onReturnToSeries,
                if (next == null) Modifier.focusRequester(focus) else Modifier, showText = true,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(22.dp), tint = it)
            }
        }
    }
}
