package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MovieDetails
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.MediaMetadataLine
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.launch

@Composable
fun MovieDetailsScreen(
    movie: MediaItem,
    isFavorite: Boolean,
    progress: PlaybackProgress? = null,
    details: MovieDetails? = null,
    isLoading: Boolean = false,
    error: String? = null,
    onPlay: (fromBeginning: Boolean) -> Unit,
    onFavoriteToggled: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val enriched = details?.takeIf { it.movie.id == movie.id }
    val display = enriched?.movie ?: movie
    val presentation = remember(display.name, display.releaseDate) {
        mediaTitlePresentation(display.name, display.releaseDate)
    }
    val title = presentation.title
    val plot = display.plot?.takeIf(String::isNotBlank)
    val resume = progress?.takeIf {
        it.kind == LibraryItemKind.Movies && it.itemId == movie.id.toString() && it.positionMillis > 0L
    }
    var showSynopsis by remember(movie.id) { mutableStateOf(false) }
    val playFocus = remember { FocusRequester() }
    val synopsisFocus = remember { FocusRequester() }
    BackHandler { if (showSynopsis) showSynopsis = false else onBack() }
    // Network completion must never move a remote user's focus away from an action.
    LaunchedEffect(movie.id, showSynopsis) {
        withFrameNanos { }
        if (showSynopsis) synopsisFocus.requestFocus() else playFocus.requestFocus()
    }

    Box(Modifier.fillMaxSize().background(Obsidian)) {
        (enriched?.backdropUrl ?: display.posterUrl)?.let { artwork ->
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.24f),
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            listOf(Obsidian.copy(alpha = 0.5f), Obsidian.copy(alpha = 0.9f), Obsidian),
        )))
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                TvActionButton(
                    if (showSynopsis) "‹  Retour au film" else "‹  Retour",
                    { if (showSynopsis) showSynopsis = false else onBack() },
                )
                Text("FILM", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
            }
            if (showSynopsis) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
                val scroll = rememberScrollState()
                val scope = rememberCoroutineScope()
                Column(
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.weight(1f).verticalScroll(scroll)
                        .onPreviewKeyEvent { event ->
                            val amount = when (event.key) {
                                Key.DirectionDown -> 160f.takeIf { scroll.canScrollForward }
                                Key.DirectionUp -> (-160f).takeIf { scroll.canScrollBackward }
                                else -> null
                            }
                            if (amount != null && event.type == KeyEventType.KeyDown) {
                                scope.launch { scroll.animateScrollBy(amount) }
                                true
                            } else false
                        }.focusRequester(synopsisFocus).focusable(),
                ) {
                    Text(plot ?: "Aucun résumé disponible.", color = TextPrimary, fontSize = 18.sp, lineHeight = 28.sp)
                    enriched?.director?.let { MovieCredit("Réalisation", it, maxLines = Int.MAX_VALUE) }
                    enriched?.cast?.let { MovieCredit("Avec", it, maxLines = Int.MAX_VALUE) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(26.dp), modifier = Modifier.weight(1f)) {
                    ChannelLogo(
                        name = title,
                        imageUrl = display.posterUrl,
                        modifier = Modifier.width(200.dp).height(300.dp),
                        cornerRadius = 16.dp,
                        contentPadding = 0.dp,
                        framed = false,
                        contentScale = ContentScale.Crop,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            title,
                            color = TextPrimary,
                            fontSize = 30.sp,
                            lineHeight = 35.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metadata = listOfNotNull(
                            catalogMetadataLabel(display.releaseDate, display.rating).takeIf(String::isNotBlank),
                            (enriched?.durationMillis ?: resume?.durationMillis?.takeIf { it > 0L })
                                ?.let(::playbackTimeLabel),
                        ).joinToString("  ·  ")
                        if (metadata.isNotBlank() || presentation.versionLabels.isNotEmpty()) {
                            MediaMetadataLine(metadata, presentation.versionLabels)
                        }
                        display.genre?.takeIf(String::isNotBlank)?.let {
                            Text(it, color = TextSecondary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            plot ?: if (isLoading) "Les informations du film arrivent…" else "Aucun résumé disponible pour ce film.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvActionButton(
                                label = resume?.let { "Reprendre à ${playbackTimeLabel(it.positionMillis)}" } ?: "Lire le film",
                                onClick = { onPlay(false) },
                                primary = true,
                                modifier = Modifier.focusRequester(playFocus).widthIn(min = 180.dp),
                            )
                            if (resume != null) TvActionButton("Depuis le début", { onPlay(true) })
                        }
                        if (resume != null && resume.durationMillis > 0L) {
                            LinearProgressIndicator(
                                progress = { (resume.positionMillis.toFloat() / resume.durationMillis).coerceIn(0f, 1f) },
                                color = ElectricCyan,
                                trackColor = SurfaceHighest,
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvActionButton(
                                if (isFavorite) "★  Dans les favoris" else "☆  Ajouter aux favoris",
                                onFavoriteToggled,
                                selected = isFavorite,
                            )
                            if (plot != null || enriched?.cast != null || enriched?.director != null) {
                                TvActionButton("Lire le résumé", { showSynopsis = true })
                            }
                        }
                        enriched?.director?.let { MovieCredit("Réalisation", it, maxLines = 1) }
                        enriched?.cast?.let { MovieCredit("Avec", it, maxLines = 2) }
                        when {
                            isLoading -> Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = ElectricCyan, strokeWidth = 2.dp)
                                Text("Chargement des informations…", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                            }
                            error != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(error, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                                TvActionButton("Réessayer les informations", onRetry)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieCredit(label: String, value: String, maxLines: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label.uppercase(), color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
        Text(value, color = TextSecondary, style = MaterialTheme.typography.bodyLarge, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}
