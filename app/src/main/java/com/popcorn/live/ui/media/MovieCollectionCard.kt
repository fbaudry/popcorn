package com.popcorn.live.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.delay

private val CollectionShade = Brush.verticalGradient(
    .26f to Color.Transparent, .72f to Obsidian.copy(.86f), .98f to Obsidian,
)

@Composable
internal fun MovieCollectionCard(
    item: MediaItem?,
    progress: PlaybackProgress?,
    resume: Boolean,
    favorite: Boolean,
    opensVersions: Boolean,
    duration: Long?,
    finish: String?,
    onSelect: (Rect?) -> Unit,
    onFavoriteToggled: (() -> Unit)?,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
    visible: Boolean,
    reduced: Boolean,
    modifier: Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var details by remember(item?.id, progress?.itemId) { mutableStateOf<MediaFocusDetails?>(null) }
    // Only the settled selection can fetch a duration or an episode still.
    if (focused && visible && item != null && details == null) {
        LaunchedEffect(item.id, progress?.itemId) {
            delay(350)
            details = loadFocusDetails(item)
        }
    }
    val episode = if (resume) progress?.episodeResumeLabel() else null
    val rawTitle = if (resume) episode?.series ?: progress?.title else item?.name
    val release = item?.releaseDate ?: details?.releaseDate
    val title = remember(rawTitle, release) { mediaTitlePresentation(rawTitle.orEmpty(), release) }
    val minutes = duration?.let { "${(it - 1) / 60_000L + 1} min" }
    val caption = when {
        finish != null && minutes != null -> "$minutes · Fin à $finish"
        resume && progress != null -> {
            if (episode != null) listOfNotNull(episode.code, progressText(progress)).joinToString(" · ")
            else {
                val elapsed = movieTimeLabel(progress.positionMillis)
                if (progress.durationMillis > progress.positionMillis) "$elapsed sur ${movieTimeLabel(progress.durationMillis)}" else elapsed
            }
        }
        else -> listOfNotNull(
            (item?.genre ?: details?.genre)?.substringBefore(',')?.takeIf { it.isNotBlank() },
            catalogReleaseYear(release) ?: title.movieYear(),
            if (opensVersions) "Versions" else title.movieEditionLabel(),
            minutes?.let { if (item?.kind == MediaKind.Series) "Ép. $it" else it } ?: details?.duration,
        ).joinToString(" · ")
    }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.onFocusChanged { focused = it.isFocused }
            // Focus only repaints. Capture the fixed target at placement, before it can receive OK.
            .then(if (!resume && item?.kind == MediaKind.Movies) {
                Modifier.onPlaced { coordinates = it }
            } else Modifier)
            .combinedClickable(
                interactionSource = null, indication = null, role = Role.Button, onClick = {
                    onSelect(coordinates?.takeIf { it.isAttached }?.boundsInRoot())
                },
                onClickLabel = when {
                    resume -> "Reprendre"
                    opensVersions -> "Voir les versions"
                    else -> "Ouvrir la fiche"
                },
                onLongClickLabel = if (favorite) "Retirer de ma liste" else "Ajouter à ma liste",
                onLongClick = onFavoriteToggled,
            )
            .then(if (focused) Modifier.border(3.dp, CinemaFocus, shape) else Modifier)
            .clip(shape).background(SurfaceHigh),
    ) {
        val artwork = if (resume) details?.resumeEpisode?.imageUrl ?: progress?.imageUrl ?: item?.posterUrl else item?.posterUrl
        if (!artwork.isNullOrBlank()) {
            AsyncImage(
                artwork, null, Modifier.fillMaxSize().movieArtworkFocus(focused, reduced),
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -.55f),
            )
        }
        Box(Modifier.fillMaxSize().background(CollectionShade))
        if (favorite && !opensVersions) Icon(
            Icons.Rounded.Star, "Dans ma liste", tint = CinemaFocus,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                .background(Obsidian.copy(.82f)).padding(3.dp).size(18.dp),
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title.movieTitleWithoutYear(), maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
            if (caption.isNotBlank()) Text(
                caption, color = if (finish != null) CinemaFocus else TextSecondary,
                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (progress != null) MovieProgressLine(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth())
    }
}
