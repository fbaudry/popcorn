package com.popcorn.live.ui.media

import androidx.compose.foundation.background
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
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
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.delay

private val CollectionShade = Brush.verticalGradient(
    .22f to Color.Transparent, .71f to Color(0xC4070915), .98f to Color(0xFC070911),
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
    reveal: State<Float>?,
    slot: Int,
    reduced: Boolean,
    modifier: Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var motion by remember { mutableStateOf<MovieTileFocus?>(null) }
    if (!reduced && motion != null) LaunchedEffect(focused) { motion?.update(focused) }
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
    val column = slot % COLLECTION_COLUMNS
    val row = slot / COLLECTION_COLUMNS
    val lag = .065f * column + .082f * row
    val first = column < 2 && row < 2
    val labelMotion = if (reveal == null || reduced) Modifier else Modifier.graphicsLayer {
        val progress = ((galleryProgress(reveal) - .45f - lag) / (.55f - lag)).coerceIn(0f, 1f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = progress
        translationY = 12.8.dp.toPx() * (1f - progress)
    }
    Box(
        modifier.onFocusChanged {
            focused = it.isFocused
            if (focused && !reduced && motion == null) motion = MovieTileFocus()
        }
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
            .graphicsLayer {
                val entrance = if (first || reveal == null || reduced) 1f
                    else ((galleryProgress(reveal) - lag) / .54f).coerceIn(0f, 1f)
                alpha = entrance
                scaleX = (motion?.scale?.value ?: 1f) * (.77f + .23f * entrance)
                scaleY = scaleX
            }
            .drawWithContent {
                val amount = if (reduced && focused) 1f else motion?.halo?.value ?: 0f
                if (amount > 0f) {
                    drawRect(Honey.copy(alpha = amount * .10f), style = Stroke(15.dp.toPx()))
                    drawRect(Honey.copy(alpha = amount * .24f), style = Stroke(7.dp.toPx()))
                }
                drawContent()
                val inset = 1.5.dp.toPx()
                drawRect(
                    Color(0xFFF0F5FF).copy(alpha = amount), Offset(inset, inset),
                    Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(2 * inset),
                )
            }
            .clipToBounds().background(TileBase)
            .then(if (focused && !resume && item?.kind == MediaKind.Movies) {
                Modifier.onPlaced { coordinates = it }
            } else Modifier),
    ) {
        val artwork = if (resume) details?.resumeEpisode?.imageUrl ?: progress?.imageUrl ?: item?.posterUrl else item?.posterUrl
        if (!artwork.isNullOrBlank()) {
            val imageMotion = if (motion == null) Modifier else Modifier.graphicsLayer {
                scaleX = motion?.drift?.value ?: 1f
                scaleY = scaleX
            }
            AsyncImage(
                artwork, null, Modifier.fillMaxSize().then(imageMotion),
                contentScale = ContentScale.Crop,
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
            Modifier.align(Alignment.BottomStart).fillMaxWidth().then(labelMotion).padding(horizontal = 14.34.dp, vertical = 10.24.dp),
            verticalArrangement = Arrangement.spacedBy(4.6.dp),
        ) {
            Copy(title.movieTitleWithoutYear(), 21, lines = 2, color = if (focused) CinemaFocus else TextPrimary)
            if (caption.isNotBlank()) {
                Copy(caption, 16, color = if (finish != null) Honey else TextPrimary, weight = FontWeight.Medium)
            }
        }
        if (progress != null) MovieProgressLine(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth())
    }
}
