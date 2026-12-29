package com.popcorn.live.ui.media

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.home.Copy
import com.popcorn.live.ui.home.Honey
import com.popcorn.live.ui.home.TileBase
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.delay

private val CollectionShade = Brush.verticalGradient(
    .10f to Color.Transparent, .68f to Color(0xB6070915), 1f to Color(0xFB070911),
)

@Composable
internal fun MovieCollectionCard(
    item: MediaItem?,
    progress: PlaybackProgress?,
    resume: Boolean,
    favorite: Boolean,
    opensVersions: Boolean,
    durationCaption: String?,
    onSelect: (Rect?) -> Unit,
    onFavoriteToggled: (() -> Unit)?,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
    visible: Boolean,
    modifier: Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var details by remember(item?.id, progress?.itemId) { mutableStateOf<MediaFocusDetails?>(null) }
    // Only the settled selection can fetch a duration or an episode still.
    LaunchedEffect(focused, visible, item?.id, progress?.itemId) {
        if (focused && visible && item != null && details == null) {
            delay(350)
            details = loadFocusDetails(item)
        }
    }
    val episode = if (resume) progress?.episodeResumeLabel() else null
    val rawTitle = if (resume) episode?.series ?: progress?.title else item?.name
    val release = item?.releaseDate ?: details?.releaseDate
    val title = remember(rawTitle, release) { mediaTitlePresentation(rawTitle.orEmpty(), release) }
    val caption = when {
        resume && progress != null -> {
            if (episode != null) listOfNotNull(episode.code, progressText(progress)).joinToString(" · ")
            else {
                val elapsed = movieTimeLabel(progress.positionMillis)
                if (progress.durationMillis > progress.positionMillis) "$elapsed sur ${movieTimeLabel(progress.durationMillis)}" else elapsed
            }
        }
        durationCaption != null -> durationCaption
        else -> listOfNotNull(
            (item?.genre ?: details?.genre)?.substringBefore(',')?.takeIf { it.isNotBlank() },
            catalogReleaseYear(release) ?: title.movieYear(),
            if (opensVersions) "Versions" else title.movieEditionLabel(),
            details?.duration,
        ).joinToString(" · ")
    }
    val scale = animateFloatAsState(
        if (focused) 1.044f else 1f,
        tween(PopcornMotion.FOCUS_MILLIS, easing = PopcornMotion.Easing), label = "Collection focus",
    )
    Box(
        modifier.onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                interactionSource = null, indication = null, role = Role.Button, onClick = { onSelect(bounds) },
                onClickLabel = when {
                    resume -> "Reprendre"
                    opensVersions -> "Voir les versions"
                    else -> "Ouvrir la fiche"
                },
                onLongClickLabel = if (favorite) "Retirer de ma liste" else "Ajouter à ma liste",
                onLongClick = onFavoriteToggled,
            )
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .then(if (focused) Modifier.border(6.dp, Honey.copy(.24f)).border(2.dp, Honey)
                else Modifier.border(1.dp, Color.White.copy(.12f)))
            .background(TileBase)
            .then(if (!resume && item?.kind == MediaKind.Movies) Modifier.onGloballyPositioned { bounds = it.boundsInRoot() } else Modifier),
    ) {
        val artwork = if (resume) details?.resumeEpisode?.imageUrl ?: progress?.imageUrl ?: item?.posterUrl else item?.posterUrl
        if (!artwork.isNullOrBlank()) {
            AsyncImage(
                artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -.55f),
            )
        }
        Box(Modifier.fillMaxSize().background(CollectionShade))
        if (favorite && !opensVersions) Icon(
            Icons.Rounded.Star, "Dans ma liste", tint = Honey,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                .background(Color.Black.copy(.64f)).padding(3.dp).size(18.dp),
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Copy(title.movieTitleWithoutYear(), 21, lines = 2, color = if (focused) CinemaFocus else TextPrimary)
            if (caption.isNotBlank()) {
                Copy(caption, 16, color = if (durationCaption != null) Honey else TextPrimary, weight = FontWeight.Medium)
            }
        }
        if (progress != null) MovieProgressLine(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth())
    }
}
