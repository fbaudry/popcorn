package com.popcorn.live.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import kotlinx.coroutines.delay

data class EpisodeControls(
    val nextEpisodeLabel: String?,
    val onNextEpisode: () -> Unit,
)

@Composable
fun EpisodePlaybackEnd(
    controls: EpisodeControls,
    onBack: () -> Unit,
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
    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(Color.Black).padding(40.dp),
    ) {
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        Text("Épisode terminé", color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
        if (controls.nextEpisodeLabel != null) {
            Text("Épisode suivant : ${controls.nextEpisodeLabel}", color = TextSecondary,
                style = MaterialTheme.typography.bodyLarge)
            TvActionButton("Lire maintenant · ${seconds}s", controls.onNextEpisode, primary = true)
        } else {
            Text("Tu as terminé les épisodes disponibles.", color = TextSecondary,
                style = MaterialTheme.typography.bodyLarge)
        }
        TvActionButton("Retour à la série", onBack, Modifier.focusRequester(focus))
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
    }
}
