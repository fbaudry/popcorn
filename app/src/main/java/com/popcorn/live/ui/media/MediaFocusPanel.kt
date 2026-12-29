package com.popcorn.live.ui.media

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress

internal data class MediaFocusDetails(
    val synopsis: String?,
    val releaseDate: String?,
    val genre: String?,
    val backdropUrl: String?,
    val duration: String? = null,
    val resumeEpisode: SeriesEpisode? = null,
    val durationMillis: Long? = null,
)

@Composable
internal fun MediaFocusPanel(
    item: MediaItem?,
    details: MediaFocusDetails?,
    progress: PlaybackProgress?,
    versions: Boolean,
    compact: Boolean,
    showAction: Boolean,
    modifier: Modifier = Modifier,
) {
    val episode = remember(progress) { progress?.episodeResumeLabel() }
    val name = item?.name ?: episode?.series ?: progress?.title ?: return
    val title = remember(name, item?.releaseDate) {
        mediaTitlePresentation(name, item?.releaseDate).movieTitleWithoutYear()
    }
    val description = episode?.description ?: details?.synopsis?.takeIf { it.isNotBlank() } ?: item?.plot
    val action = when {
        progress != null -> "Reprendre"
        versions -> "Voir les versions"
        else -> "Ouvrir la fiche"
    }
    // Keep the grid still as the synopsis arrives. Leave room for both rows when resuming.
    Column(
        modifier.fillMaxWidth(.6f).height(if (compact) 66.dp else 128.dp).padding(start = 5.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                title, Modifier.weight(1f, fill = false), color = TextPrimary,
                style = if (compact) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium,
                maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
            )
            if (compact && showAction) MovieOpenHint(action)
        }
        Text(
            description.orEmpty(), Modifier.weight(1f).padding(top = 4.dp),
            style = MaterialTheme.typography.bodyLarge, color = TextSecondary,
            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
        )
        if (!compact && showAction) MovieOpenHint(action)
    }
}

@Composable
internal fun MovieOpenHint(label: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "OK", Modifier.border(1.dp, CinemaFocus, RoundedCornerShape(5.dp)).padding(horizontal = 7.dp, vertical = 1.dp),
            color = CinemaFocus, style = MaterialTheme.typography.titleSmall,
        )
        Text(label, color = CinemaFocus, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

internal fun progressText(item: PlaybackProgress): String =
    if (item.durationMillis > item.positionMillis) {
        "Il reste ${playbackTimeLabel(item.durationMillis - item.positionMillis)}"
    } else {
        "Reprendre à ${playbackTimeLabel(item.positionMillis)}"
    }
