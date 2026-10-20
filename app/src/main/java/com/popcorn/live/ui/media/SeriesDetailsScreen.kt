package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.MediaMetadataLine
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.launch

@Composable
fun SeriesDetailsScreen(
    series: MediaItem,
    state: MediaUiState,
    onBack: () -> Unit,
    onEpisodeSelected: (MediaItem, SeriesEpisode) -> Unit,
    onSeasonSelected: (Int) -> Unit,
    onWatchedChanged: (String, Boolean) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    onRetry: () -> Unit,
) {
    val details = state.seriesDetails
    val viewing = state.seriesViewing
    val rawTitle = details?.name ?: series.name
    val releaseDate = details?.releaseDate ?: series.releaseDate
    val presentation = remember(rawTitle, releaseDate) { mediaTitlePresentation(rawTitle, releaseDate) }
    val title = presentation.title
    val plot = (details?.plot ?: series.plot)?.takeIf(String::isNotBlank)
    var showSynopsis by remember(series.id) { mutableStateOf(false) }
    val primaryFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val synopsisFocus = remember { FocusRequester() }
    val seasonFocus = remember { FocusRequester() }
    BackHandler { if (showSynopsis) showSynopsis = false else onBack() }

    LaunchedEffect(series.id, state.isLoadingDetails, viewing.primaryEpisode != null, showSynopsis) {
        withFrameNanos { }
        if (showSynopsis) synopsisFocus.requestFocus()
        else if (!state.isLoadingDetails && viewing.primaryEpisode != null) primaryFocus.requestFocus()
        else backFocus.requestFocus()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
            .background(Brush.linearGradient(listOf(Obsidian, Color(0xFF111E2C), Obsidian)))
            .padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
        if (showSynopsis) {
            TvActionButton("Retour aux épisodes", { showSynopsis = false }, Modifier.focusRequester(synopsisFocus))
            Text(title, color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            Column(Modifier.weight(1f).verticalScroll(scroll).onPreviewKeyEvent { event ->
                val amount = when (event.key) {
                    Key.DirectionDown -> 160f.takeIf { scroll.canScrollForward }
                    Key.DirectionUp -> (-160f).takeIf { scroll.canScrollBackward }
                    else -> null
                }
                if (amount != null && event.type == KeyEventType.KeyDown) {
                    scope.launch { scroll.animateScrollBy(amount) }
                    true
                } else false
            }.focusable()) {
                Text(plot.orEmpty(), color = TextSecondary, fontSize = 18.sp, lineHeight = 28.sp)
            }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            TvActionButton("‹  Retour", onBack, Modifier.focusRequester(backFocus))
            Text("SÉRIE", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
            if (viewing.episodes.isNotEmpty()) {
                Text(
                    "${viewing.watchedCount} / ${viewing.episodes.size} épisodes vus",
                    color = TextSecondary, style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.height(168.dp)) {
            ChannelLogo(
                name = title,
                imageUrl = details?.coverUrl ?: series.posterUrl,
                modifier = Modifier.width(112.dp).height(168.dp),
                cornerRadius = 12.dp, contentPadding = 0.dp, framed = false, contentScale = ContentScale.Crop,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = 25.sp, lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val metadata = listOfNotNull(
                    catalogMetadataLabel(releaseDate, details?.rating ?: series.rating).takeIf(String::isNotBlank),
                    (details?.genre ?: series.genre)?.takeIf(String::isNotBlank),
                ).joinToString("  ·  ")
                if (metadata.isNotEmpty() || presentation.versionLabels.isNotEmpty()) {
                    MediaMetadataLine(metadata, presentation.versionLabels)
                }
                Text(plot ?: "Aucun résumé disponible.", color = TextSecondary,
                    style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.width(232.dp)) {
                viewing.primaryEpisode?.let { episode ->
                    TvActionButton(viewing.primaryAction, { onEpisodeSelected(series, episode) },
                        Modifier.fillMaxWidth().focusRequester(primaryFocus), primary = true)
                }
                TvActionButton(
                    if (series.id in state.favoriteItemIds) "★  Dans les favoris" else "☆  Ajouter aux favoris",
                    { onFavoriteToggled(series) }, Modifier.fillMaxWidth(),
                )
                if (plot != null) TvActionButton("Lire le résumé", { showSynopsis = true },
                    Modifier.fillMaxWidth().focusProperties {
                        if (viewing.selectedSeason != null) down = seasonFocus
                    })
            }
        }
        when {
            state.isLoadingDetails -> Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = ElectricCyan)
                    Text("Chargement des épisodes…", color = TextSecondary)
                }
            }
            state.detailsError != null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(state.detailsError, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                TvActionButton("Réessayer", onRetry)
            }
            viewing.episodes.isEmpty() -> Text("Aucun épisode disponible pour cette série.", color = TextSecondary)
            else -> {
                val seasonState = rememberLazyListState(
                    initialFirstVisibleItemIndex = viewing.seasons.indexOf(viewing.selectedSeason).coerceAtLeast(0),
                )
                LaunchedEffect(viewing.selectedSeason) {
                    val index = viewing.seasons.indexOf(viewing.selectedSeason)
                    if (index >= 0 && seasonState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                        seasonState.animateScrollToItem(index)
                    }
                }
                LazyRow(state = seasonState, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(viewing.seasons, key = { it }) { season ->
                        TvActionButton(seasonLabel(season), { onSeasonSelected(season) },
                            modifier = if (season == viewing.selectedSeason) Modifier.focusRequester(seasonFocus) else Modifier,
                            selected = season == viewing.selectedSeason)
                    }
                }
                key(series.id, viewing.selectedSeason) {
                    val episodes = viewing.visibleEpisodes
                    val listState = rememberLazyListState(
                        initialFirstVisibleItemIndex = episodes.indexOfFirst { it.id == viewing.primaryEpisode?.id }.coerceAtLeast(0),
                    )
                    LazyColumn(
                        state = listState, verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp), modifier = Modifier.weight(1f),
                    ) {
                        items(episodes, key = { it.id }) { episode ->
                            SeriesEpisodeRow(
                                seriesName = rawTitle, episode = episode,
                                watched = episode.id in viewing.watchedEpisodeIds,
                                progress = viewing.progressByEpisodeId[episode.id],
                                onPlay = { onEpisodeSelected(series, episode) },
                                onWatchedChanged = { onWatchedChanged(episode.id, it) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesEpisodeRow(
    seriesName: String,
    episode: SeriesEpisode,
    watched: Boolean,
    progress: PlaybackProgress?,
    onPlay: () -> Unit,
    onWatchedChanged: (Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f).height(66.dp).clip(shape)
                .background(if (focused) SurfaceHighest else SurfaceHigh)
                .border(2.dp, if (focused) ElectricCyan else Color.Transparent, shape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onPlay)
                .padding(horizontal = 16.dp, vertical = 7.dp),
        ) {
            Text(episodeLabel(episode), color = ElectricCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.width(82.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(episodeDisplayTitle(seriesName, episode), color = TextPrimary, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        progress != null -> "Reprendre à ${playbackTimeLabel(progress.positionMillis)}"
                        watched -> "Vu · Relancer l’épisode"
                        else -> "Lire l’épisode"
                    }, color = TextSecondary, fontSize = 12.sp,
                )
                if (progress != null && progress.durationMillis > 0L) Box(Modifier.fillMaxWidth().height(3.dp).background(SurfaceHighest)) {
                    Box(Modifier.fillMaxWidth((progress.positionMillis.toFloat() / progress.durationMillis).coerceIn(0f, 1f))
                        .height(3.dp).background(ElectricCyan))
                }
            }
        }
        TvActionButton(
            label = if (watched) "✓  Vu" else "Marquer vu",
            onClick = { onWatchedChanged(!watched) }, modifier = Modifier.width(138.dp), selected = watched,
            description = "${episodeLabel(episode)} : ${if (watched) "marquer non vu" else "marquer vu"}",
        )
    }
}
