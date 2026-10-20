package com.popcorn.live.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

/** Display-only EPG data, independent from the provider and its timestamps. */
data class PlayerProgramInfo(
    val title: String,
    val timeRange: String,
    val progress: Float? = null,
)

data class LiveChannelControls(
    val canChangeChannel: Boolean,
    val onPreviousChannel: () -> Unit,
    val onNextChannel: () -> Unit,
    val currentProgram: PlayerProgramInfo? = null,
    val nextProgram: PlayerProgramInfo? = null,
    val isLoadingPrograms: Boolean = false,
)

@Composable
internal fun LivePlaybackOverlay(
    content: PlayerContent,
    controls: LiveChannelControls,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onBack: () -> Unit,
    onTrackSelection: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(content.key) {
        withFrameNanos { }
        playFocus.requestFocus()
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(
                Brush.verticalGradient(listOf(Color.Transparent, Obsidian.copy(alpha = 0.94f), Obsidian)),
            )
            .padding(start = 36.dp, top = 56.dp, end = 36.dp, bottom = 26.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(
                name = content.title,
                imageUrl = content.imageUrl,
                modifier = Modifier.size(48.dp),
                cornerRadius = 12.dp,
                contentPadding = 5.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "EN DIRECT",
                    color = ElectricCyan,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    catalogDisplayTitle(content.title),
                    color = TextPrimary,
                    style = MaterialTheme.typography.headlineLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TvActionButton("Retour aux chaînes", onBack)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val current = controls.currentProgram
                Text(
                    current?.let { "MAINTENANT · ${it.timeRange}" } ?: "MAINTENANT",
                    color = ElectricCyan,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    current?.title ?: if (controls.isLoadingPrograms) {
                        "Chargement du programme…"
                    } else {
                        "Programme non renseigné"
                    },
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                current?.progress?.takeIf(Float::isFinite)?.let { progress ->
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = ElectricCyan,
                        trackColor = TextSecondary.copy(alpha = 0.25f),
                    )
                }
            }
            controls.nextProgram?.let { next ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "ENSUITE · ${next.timeRange}",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        next.title,
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (controls.canChangeChannel) {
                TvActionButton("‹ Précédente", controls.onPreviousChannel)
            }
            TvActionButton(
                label = if (isPlaying) "Pause" else "Reprendre",
                onClick = onTogglePlay,
                primary = true,
                modifier = Modifier.focusRequester(playFocus).widthIn(min = 140.dp),
            )
            if (controls.canChangeChannel) {
                TvActionButton("Suivante ›", controls.onNextChannel)
            }
            if (onTrackSelection != null) TvActionButton("Audio et sous-titres", onTrackSelection)
        }
        Text(
            if (controls.canChangeChannel) "↑ ↓  Zapper     OK  Commandes" else "OK  Commandes",
            color = TextSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
internal fun PlaybackLoadingOverlay() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .background(Obsidian.copy(alpha = 0.85f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .padding(20.dp),
        ) {
            CircularProgressIndicator(Modifier.size(28.dp), color = ElectricCyan, strokeWidth = 3.dp)
            Text("Chargement de la vidéo…", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun PlaybackFailureOverlay(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onNextChannel: (() -> Unit)? = null,
) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        retryFocus.requestFocus()
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(Obsidian.copy(alpha = 0.97f))
            .padding(40.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Text("La lecture s’est interrompue", color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
        Text(message, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TvActionButton("Réessayer", onRetry, Modifier.focusRequester(retryFocus), primary = true)
            onNextChannel?.let { TvActionButton("Chaîne suivante", it) }
            TvActionButton("Retour", onBack)
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
internal fun PlayerTitleOverlay(
    content: PlayerContent,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(Obsidian.copy(alpha = 0.86f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(content.label, color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
            Text(
                content.title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
