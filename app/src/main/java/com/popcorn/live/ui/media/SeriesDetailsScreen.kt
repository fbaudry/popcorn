package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.components.MediaMetadataLine
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.Accent
import com.popcorn.live.ui.theme.CatalogBackground
import com.popcorn.live.ui.theme.FocusSurface
import com.popcorn.live.ui.theme.OutlineGhost
import com.popcorn.live.ui.theme.PopcornMotion
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.SurfaceHighest
import com.popcorn.live.ui.theme.SurfaceLow
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun SeriesDetailsScreen(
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
    val plot = (details?.plot ?: series.plot)?.takeIf(String::isNotBlank)
    val cover = details?.coverUrl?.takeIf(String::isNotBlank) ?: series.posterUrl
    val backFocus = remember { FocusRequester() }
    val synopsisFocus = remember { FocusRequester() }
    val synopsisBackFocus = remember { FocusRequester() }
    val seasonFocus = remember { FocusRequester() }
    val seasonStates = rememberSaveableStateHolder()
    var showSynopsis by rememberSaveable { mutableStateOf(false) }
    var restoreSynopsisFocus by remember { mutableStateOf(false) }
    var focusEpisodeOnEntry by remember { mutableStateOf(true) }
    var moveToEpisode by remember { mutableStateOf(false) }
    var playbackOriginSeason by rememberSaveable { mutableStateOf<Int?>(null) }
    // A next-episode callback can select another season while the catalogue is off screen.
    var restorePlaybackSeason by remember { mutableStateOf(playbackOriginSeason) }
    val season = viewing.selectedSeason
    val seasons = viewing.seasons
    val episodes = viewing.visibleEpisodes
    val canShowEpisodes = !state.isLoadingDetails && state.detailsError == null && episodes.isNotEmpty()

    fun closeSynopsis() {
        focusEpisodeOnEntry = false
        restoreSynopsisFocus = true
        showSynopsis = false
    }

    BackHandler { if (showSynopsis) closeSynopsis() else onBack() }

    LaunchedEffect(season, restorePlaybackSeason, canShowEpisodes) {
        val origin = restorePlaybackSeason ?: return@LaunchedEffect
        if (!state.isLoadingDetails) {
            if (origin != season && origin in seasons) {
                onSeasonSelected(origin)
            } else {
                restorePlaybackSeason = null
                playbackOriginSeason = null
            }
        }
    }

    LaunchedEffect(showSynopsis, canShowEpisodes, state.isLoadingDetails) {
        withFrameNanos { }
        when {
            showSynopsis -> synopsisBackFocus.requestFocus()
            restoreSynopsisFocus -> {
                restoreSynopsisFocus = false
                synopsisFocus.requestFocus()
            }
            !canShowEpisodes -> backFocus.requestFocus()
            else -> Unit
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
            .background(CatalogBackground)
            .padding(horizontal = 34.dp, vertical = 18.dp),
    ) {
        if (showSynopsis) {
            SeriesSynopsis(presentation.title, plot.orEmpty(), synopsisBackFocus, ::closeSynopsis)
            return@Column
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvActionButton("‹ Retour", onBack, Modifier.focusRequester(backFocus))
            Column(Modifier.weight(1f)) {
                Text(
                    text = presentation.title,
                    color = TextPrimary,
                    style = MaterialTheme.typography.displaySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val metadata = listOfNotNull(
                    catalogMetadataLabel(releaseDate, details?.rating ?: series.rating).takeIf(String::isNotBlank),
                    (details?.genre ?: series.genre)?.takeIf(String::isNotBlank),
                ).joinToString(" · ")
                if (metadata.isNotBlank() || presentation.versionLabels.isNotEmpty()) {
                    MediaMetadataLine(metadata, presentation.versionLabels)
                }
            }
            if (plot != null) {
                TvActionButton("Synopsis", { showSynopsis = true }, Modifier.focusRequester(synopsisFocus))
            }
            val favorite = series.id in state.favoriteItemIds
            TvActionButton(
                label = if (favorite) "★ Favori" else "☆ Favori",
                onClick = { onFavoriteToggled(series) },
                selected = favorite,
                description = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
            )
        }

        when {
            state.isLoadingDetails -> Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = Accent)
                    Text("Chargement des épisodes…", color = TextSecondary)
                }
            }
            state.detailsError != null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(state.detailsError, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                TvActionButton("Réessayer", onRetry)
            }
            episodes.isEmpty() || season == null ->
                Text("Aucun épisode disponible pour cette série.", color = TextSecondary)
            else -> {
                val seasonIndex = seasons.indexOf(season).coerceAtLeast(0)
                val seasonList = rememberLazyListState(initialFirstVisibleItemIndex = seasonIndex)
                LaunchedEffect(season, seasonIndex) {
                    if (seasonList.layoutInfo.visibleItemsInfo.none { it.key == season }) {
                        seasonList.scrollToItem(seasonIndex)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    LazyRow(
                        state = seasonList,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                            if (event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown) {
                                moveToEpisode = true
                                true
                            } else false
                        },
                    ) {
                        items(count = seasons.size, key = { seasons[it] }) { index ->
                            val item = seasons[index]
                            TvActionButton(
                                label = seasonLabel(item),
                                onClick = { onSeasonSelected(item) },
                                modifier = if (item == season) Modifier.focusRequester(seasonFocus) else Modifier,
                                selected = item == season,
                            )
                        }
                    }
                    Text(
                        text = "${viewing.watchedCount} / ${viewing.episodes.size} épisodes vus",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                seasonStates.SaveableStateProvider(season) {
                    SeriesEpisodes(
                        seriesTitle = rawTitle,
                        cover = cover,
                        viewing = viewing,
                        episodes = episodes,
                        seasonFocus = seasonFocus,
                        moveToEpisode = moveToEpisode || (
                            focusEpisodeOnEntry && (restorePlaybackSeason == null || season == restorePlaybackSeason)
                        ),
                        onEpisodeFocused = {
                            focusEpisodeOnEntry = false
                            moveToEpisode = false
                        },
                        onPlay = { episode ->
                            playbackOriginSeason = episode.season
                            onEpisodeSelected(series, episode)
                        },
                        onWatchedChanged = onWatchedChanged,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesSynopsis(
    title: String,
    plot: String,
    backFocus: FocusRequester,
    onClose: () -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    TvActionButton("Retour aux épisodes", onClose, Modifier.focusRequester(backFocus))
    Text(title, color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).onPreviewKeyEvent { event ->
            val amount = when (event.key) {
                Key.DirectionDown -> 160f.takeIf { scroll.canScrollForward }
                Key.DirectionUp -> (-160f).takeIf { scroll.canScrollBackward }
                else -> null
            }
            if (amount != null && event.type == KeyEventType.KeyDown) {
                scope.launch { scroll.animateScrollBy(amount) }
                true
            } else false
        }.focusable(),
    ) {
        Text(plot, color = TextSecondary, fontSize = 18.sp, lineHeight = 28.sp)
    }
}

@Composable
private fun SeriesEpisodes(
    seriesTitle: String,
    cover: String?,
    viewing: SeriesViewingState,
    episodes: List<SeriesEpisode>,
    seasonFocus: FocusRequester,
    moveToEpisode: Boolean,
    onEpisodeFocused: () -> Unit,
    onPlay: (SeriesEpisode) -> Unit,
    onWatchedChanged: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focusedEpisodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedIndex by rememberSaveable { mutableIntStateOf(0) }
    val targetIndex = episodeFocusIndex(
        episodes = episodes,
        primaryEpisodeId = viewing.primaryEpisode?.id,
        watchedEpisodeIds = viewing.watchedEpisodeIds,
        rememberedEpisodeId = focusedEpisodeId,
        rememberedIndex = focusedIndex,
    )
    val focusedEpisode = episodes[targetIndex]
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = targetIndex)
    val episodeFocus = remember { FocusRequester() }
    val watchedFocus = remember { FocusRequester() }

    LaunchedEffect(moveToEpisode, focusedEpisode.id) {
        if (!moveToEpisode) return@LaunchedEffect
        if (listState.layoutInfo.visibleItemsInfo.none { it.key == focusedEpisode.id }) {
            listState.scrollToItem(targetIndex)
        }
        snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { items ->
            items.any { it.key == focusedEpisode.id }
        }
        repeat(4) {
            withFrameNanos { }
            if (runCatching { episodeFocus.requestFocus() }.getOrDefault(false)) {
                onEpisodeFocused()
                return@LaunchedEffect
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier.weight(1.45f),
        ) {
            itemsIndexed(episodes, key = { _, episode -> episode.id }) { index, episode ->
                val rowModifier = if (episode.id == focusedEpisode.id) {
                    Modifier.focusRequester(episodeFocus)
                } else Modifier
                SeriesEpisodeRow(
                    title = episodeDisplayTitle(seriesTitle, episode),
                    episode = episode,
                    watched = episode.id in viewing.watchedEpisodeIds,
                    resumable = episode.id in viewing.progressByEpisodeId,
                    onPlay = { onPlay(episode) },
                    modifier = rowModifier.focusProperties {
                        right = watchedFocus
                        if (index == 0) up = seasonFocus
                    }.onFocusChanged {
                        if (it.isFocused) {
                            focusedEpisodeId = episode.id
                            focusedIndex = index
                            onEpisodeFocused()
                        }
                    },
                )
            }
        }
        EpisodeContext(
            seriesTitle = seriesTitle,
            cover = cover,
            episode = focusedEpisode,
            watched = focusedEpisode.id in viewing.watchedEpisodeIds,
            progress = viewing.progressByEpisodeId[focusedEpisode.id],
            onWatchedToggled = {
                val episodeId = focusedEpisodeId?.takeIf { id -> episodes.any { it.id == id } } ?: focusedEpisode.id
                onWatchedChanged(episodeId, episodeId !in viewing.watchedEpisodeIds)
            },
            watchedModifier = Modifier.focusRequester(watchedFocus).focusProperties {
                left = episodeFocus
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
                right = FocusRequester.Cancel
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SeriesEpisodeRow(
    title: String,
    episode: SeriesEpisode,
    watched: Boolean,
    resumable: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
            .background(if (focused) SurfaceHighest else SurfaceHigh)
            .border(2.dp, if (focused) FocusSurface else OutlineGhost, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onPlay)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = episodeLabel(episode),
            color = TextSecondary,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.widthIn(min = 54.dp),
        )
        Text(
            text = title,
            color = TextPrimary,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (watched || resumable) {
            Text(
                text = if (resumable) "À reprendre" else "✓ Vu",
                color = Accent,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun EpisodeContext(
    seriesTitle: String,
    cover: String?,
    episode: SeriesEpisode,
    watched: Boolean,
    progress: PlaybackProgress?,
    onWatchedToggled: () -> Unit,
    watchedModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val fade = remember(episode.id) { Animatable(.75f) }
    LaunchedEffect(fade) {
        fade.animateTo(1f, tween(PopcornMotion.CONTEXT_MILLIS, easing = PopcornMotion.Easing))
    }
    val title = episodeDisplayTitle(seriesTitle, episode)
    val shape = RoundedCornerShape(14.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize().clip(shape).background(SurfaceLow)
            .border(1.dp, OutlineGhost, shape)
            .padding(12.dp),
    ) {
        ChannelLogo(
            name = seriesTitle,
            imageUrl = cover,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = 0.dp,
            contentScale = ContentScale.Crop,
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.graphicsLayer { alpha = fade.value },
        ) {
            Text(episodeLabel(episode), color = TextSecondary, style = MaterialTheme.typography.labelLarge)
            Text(
                title,
                color = TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (progress != null) {
                Text(
                    "Reprendre à ${playbackTimeLabel(progress.positionMillis)}",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (progress.durationMillis > 0) {
                    val fraction = (progress.positionMillis.toFloat() / progress.durationMillis).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(3.dp).background(SurfaceHighest)) {
                        Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(Accent))
                    }
                }
            }
        }
        val watchedAction = if (watched) "Marquer non vu" else "Marquer vu"
        TvActionButton(
            label = watchedAction,
            onClick = onWatchedToggled,
            modifier = watchedModifier,
            selected = watched,
            description = "$watchedAction · $title",
        )
    }
}
