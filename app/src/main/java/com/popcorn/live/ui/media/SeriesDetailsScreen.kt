package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.CinemaStyle
import com.popcorn.live.ui.theme.FocusText
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.SurfaceHigh
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.flow.first

@Composable
internal fun SeriesDetailsScreen(
    series: MediaItem,
    state: MediaUiState,
    onBack: () -> Unit,
    onEpisodeSelected: (MediaItem, SeriesEpisode, Boolean) -> Unit,
    onSeasonSelected: (Int) -> Unit,
    onWatchedChanged: (String, Boolean) -> Unit,
    onFavoriteToggled: (MediaItem) -> Unit,
    onRetry: () -> Unit,
) {
    val details = state.seriesDetails?.takeIf { it.seriesId == series.id }
    val viewing = state.seriesViewing
    val releaseDate = details?.releaseDate ?: series.releaseDate
    val presentation = mediaTitlePresentation(series.name, releaseDate)
    val plot = (details?.plot ?: series.plot)?.takeIf(String::isNotBlank)
    val primary = viewing.primaryEpisode
    val resume = primary?.let { viewing.progressByEpisodeId[it.id] }
    val backFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val synopsisFocus = remember { FocusRequester() }
    val seasonFocus = remember { FocusRequester() }
    val episodeFocus = remember { FocusRequester() }
    val seasonStates = rememberSaveableStateHolder()
    var showSynopsis by rememberSaveable { mutableStateOf(false) }
    var restoreSynopsisFocus by remember { mutableStateOf(false) }
    var returningEpisode by remember { mutableStateOf(state.lastPlayedEpisodeId) }
    var browsed by remember { mutableStateOf(false) }
    val seasons = remember(viewing.episodes) { viewing.seasons }
    var browsingSeason by remember { mutableStateOf<Int?>(null) }
    val season = browsingSeason?.takeIf { it in seasons } ?: viewing.selectedSeason
    val episodes = remember(viewing.episodes, season) { viewing.episodes.filter { it.season == season } }
    val ready = !state.isLoadingDetails && state.detailsError == null && details != null && episodes.isNotEmpty()
    val metadata = listOfNotNull(
        catalogMetadataLabel(releaseDate, details?.rating ?: series.rating).takeIf(String::isNotBlank),
        seasons.size.takeIf { it > 0 }?.let { if (it == 1) "1 saison" else "$it saisons" },
        presentation.versionLabels.takeIf { it.isNotEmpty() }?.joinToString("  "),
        (details?.genre ?: series.genre)?.takeIf(String::isNotBlank),
    ).joinToString("   ·   ")

    fun closeSynopsis() {
        restoreSynopsisFocus = true
        showSynopsis = false
    }

    BackHandler { if (showSynopsis) closeSynopsis() else onBack() }
    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown) browsed = true
            false
        },
    ) {
        MediaBackdrop(details?.backdropUrl, details?.coverUrl ?: series.posterUrl)
        if (showSynopsis) {
            MediaSynopsis(presentation.title, plot, ::closeSynopsis)
            return@Box
        }
        LaunchedEffect(Unit) {
            if (restoreSynopsisFocus) {
                synopsisFocus.requestFocus()
                restoreSynopsisFocus = false
            } else if (returningEpisode == null || !ready) {
                playFocus.requestFocus()
            }
        }
        Box(Modifier.matchParentSize().background(
            Brush.verticalGradient(.28f to Color.Transparent, .61f to Obsidian, 1f to Obsidian),
        ))
        Column(Modifier.fillMaxSize().padding(horizontal = 62.dp, vertical = 32.dp)) {
            MovieAction(
                "Retour", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onBack,
                Modifier.focusRequester(backFocus).focusProperties { down = playFocus },
            )
            Column(
                Modifier.fillMaxWidth(.62f).weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
            ) {
                if (metadata.isNotBlank()) {
                    Text(metadata, color = TextSecondary, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(presentation.title, color = TextPrimary, style = MaterialTheme.typography.displayLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (plot != null) {
                    Text(plot, color = TextPrimary, style = MaterialTheme.typography.bodyLarge,
                        fontSize = 18.sp, lineHeight = 24.sp, maxLines = if (resume != null) 1 else 2,
                        overflow = TextOverflow.Ellipsis)
                }
                if (resume != null) {
                    Text(
                        "${episodeLabel(primary)}  ·  ${episodeDisplayTitle(presentation.title, primary)}",
                        Modifier.padding(top = 6.dp), color = TextPrimary, style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    MediaResumeTime(resume)
                } else if (!ready && !state.isLoadingDetails) {
                    Text(state.detailsError ?: "Aucun épisode disponible pour cette série.",
                        color = TextSecondary, style = MaterialTheme.typography.titleMedium)
                }
            }
            val favorite = series.id in state.favoriteItemIds
            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                modifier = Modifier.fillMaxWidth().focusProperties {
                    up = backFocus
                    if (ready) down = seasonFocus
                },
            ) {
                MovieAction(
                    when {
                        state.isLoadingDetails -> "Chargement des épisodes…"
                        ready -> viewing.primaryAction
                        else -> "Réessayer"
                    },
                    if (ready) Icons.Rounded.PlayArrow else Icons.Rounded.Refresh,
                    {
                        if (ready && primary != null) onEpisodeSelected(series, primary, false)
                        else if (!state.isLoadingDetails) onRetry()
                    },
                    Modifier.focusRequester(playFocus),
                )
                if (resume != null) {
                    MovieAction("Depuis le début", Icons.Rounded.Refresh, { onEpisodeSelected(series, primary, true) })
                }
                MovieAction(
                    "Ma liste", if (favorite) Icons.Rounded.Check else Icons.Rounded.Add, { onFavoriteToggled(series) },
                    description = if (favorite) "Retirer de ma liste" else "Ajouter à ma liste",
                )
                if (plot != null) {
                    MovieAction("Synopsis", Icons.Rounded.Info, { showSynopsis = true }, Modifier.focusRequester(synopsisFocus))
                }
            }
            if (ready && season != null) {
                val seasonIndex = seasons.indexOf(season).coerceAtLeast(0)
                val seasonList = rememberLazyListState(initialFirstVisibleItemIndex = (seasonIndex - 3).coerceAtLeast(0))
                LaunchedEffect(season) {
                    val visible = snapshotFlow { seasonList.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
                    if (visible.none { it.key == season }) seasonList.scrollToItem(seasonIndex)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    LazyRow(state = seasonList, modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(seasons, key = { it }) { number ->
                            val current = number == season
                            var focused by remember { mutableStateOf(false) }
                            Column(
                                (if (current) Modifier.focusRequester(seasonFocus) else Modifier)
                                    .focusProperties { up = playFocus; down = episodeFocus }
                                    .onFocusChanged {
                                        focused = it.isFocused
                                        if (focused && !current) {
                                            browsingSeason = number
                                            onSeasonSelected(number)
                                        }
                                    }
                                    .border(2.dp, if (focused) CinemaFocus else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable(interactionSource = null, indication = null, role = Role.Tab) {
                                        episodeFocus.requestFocus()
                                    }
                                    .semantics { selected = current }
                                    .padding(horizontal = 9.dp, vertical = 8.dp),
                            ) {
                                Text(seasonLabel(number), style = CinemaStyle.ActionLabel,
                                    color = if (current) CinemaFocus else TextSecondary,
                                    fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                                    textDecoration = if (current) TextDecoration.Underline else null)
                            }
                        }
                    }
                    val count = viewing.watchedCount
                    Text(
                        if (count == 1) "1 épisode vu sur ${viewing.episodes.size}" else "$count épisodes vus sur ${viewing.episodes.size}",
                        Modifier.padding(start = 16.dp), color = TextSecondary, style = MaterialTheme.typography.titleMedium,
                    )
                }
                seasonStates.SaveableStateProvider(season) {
                    SeriesEpisodes(
                        seriesTitle = presentation.title,
                        viewing = viewing,
                        episodes = episodes,
                        seasonFocus = seasonFocus,
                        episodeFocus = episodeFocus,
                        returningEpisode = returningEpisode.takeUnless { browsed },
                        onEpisodeFocused = { returningEpisode = null },
                        onPlay = { onEpisodeSelected(series, it, false) },
                        onWatchedChanged = onWatchedChanged,
                    )
                }
            }
        }
    }
}

private object KeepWholeEpisodes : BringIntoViewSpec

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SeriesEpisodes(
    seriesTitle: String,
    viewing: SeriesViewingState,
    episodes: List<SeriesEpisode>,
    seasonFocus: FocusRequester,
    episodeFocus: FocusRequester,
    returningEpisode: String?,
    onEpisodeFocused: () -> Unit,
    onPlay: (SeriesEpisode) -> Unit,
    onWatchedChanged: (String, Boolean) -> Unit,
) {
    var focusedEpisodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedIndex by rememberSaveable { mutableIntStateOf(0) }
    val targetIndex = episodeFocusIndex(
        episodes = episodes,
        primaryEpisodeId = viewing.primaryEpisode?.id,
        watchedEpisodeIds = viewing.watchedEpisodeIds,
        rememberedEpisodeId = returningEpisode ?: focusedEpisodeId,
        rememberedIndex = focusedIndex,
    )
    val focused = episodes[targetIndex]
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (targetIndex - 1).coerceAtLeast(0))
    val watchedFocus = remember { FocusRequester() }
    LaunchedEffect(returningEpisode, focused.id) {
        val visible = snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        if (visible.none { it.key == focused.id }) listState.scrollToItem(targetIndex)
        if (returningEpisode != null) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { items -> items.any { it.key == focused.id } }
            withFrameNanos { }
            episodeFocus.requestFocus()
        }
    }
    var rowFocused by remember { mutableStateOf(false) }
    var actionFocused by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = (maxWidth - 24.dp) / 4
        Column {
            CompositionLocalProvider(LocalBringIntoViewSpec provides KeepWholeEpisodes) {
                LazyRow(
                    state = listState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { rowFocused = it.hasFocus },
                ) {
                    itemsIndexed(episodes, key = { _, episode -> episode.id }) { index, episode ->
                        SeriesEpisodeCard(
                            title = episodeDisplayTitle(seriesTitle, episode),
                            episode = episode,
                            watched = episode.id in viewing.watchedEpisodeIds,
                            progress = viewing.progressByEpisodeId[episode.id],
                            onPlay = { onPlay(episode) },
                            modifier = Modifier.width(width)
                                .then(if (episode.id == focused.id) Modifier.focusRequester(episodeFocus) else Modifier)
                                .focusProperties { up = seasonFocus; down = watchedFocus }
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        focusedEpisodeId = episode.id
                                        focusedIndex = index
                                        onEpisodeFocused()
                                    }
                                },
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.CenterStart) {
                if (rowFocused || actionFocused) {
                    val watched = focused.id in viewing.watchedEpisodeIds
                    val label = if (watched) "Marquer non vu" else "Marquer vu"
                    val progress = viewing.progressByEpisodeId[focused.id]
                    val warning = if (!watched && progress != null) {
                        "La reprise à ${movieTimeLabel(progress.positionMillis)} sera effacée."
                    } else null
                    val code = episodeLabel(focused)
                    val column by remember(listState, targetIndex) {
                        derivedStateOf { (targetIndex - listState.firstVisibleItemIndex).coerceIn(0, 3) }
                    }
                    val left = (width + 8.dp) * column
                    val context = listOfNotNull(code, warning).joinToString("   ·   ")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (actionFocused && column >= 2) {
                            Text(context, Modifier.width(left).padding(end = 16.dp), color = TextSecondary,
                                textAlign = TextAlign.End, style = MaterialTheme.typography.titleMedium)
                        } else Spacer(Modifier.width(left))
                        Row(
                            Modifier.width(width).height(50.dp).focusRequester(watchedFocus)
                                .onFocusChanged { actionFocused = it.isFocused }
                                .focusProperties { up = episodeFocus }
                                .clickable(interactionSource = null, indication = null, role = Role.Button) {
                                    onWatchedChanged(focused.id, !watched)
                                }.semantics { contentDescription = "$label · $context" },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            if (actionFocused) {
                                Box(Modifier.size(38.dp).background(CinemaFocus, CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Text("✓", Modifier.clearAndSetSemantics { }, color = FocusText, fontSize = 23.sp)
                                }
                                Text(label, Modifier.clearAndSetSemantics { }, color = CinemaFocus,
                                    style = MaterialTheme.typography.titleLarge)
                            } else {
                                Text("OK  Lire    ↓  $label", Modifier.clearAndSetSemantics { },
                                    color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        if (actionFocused && column < 2) {
                            Text(context, color = TextSecondary, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesEpisodeCard(
    title: String,
    episode: SeriesEpisode,
    watched: Boolean,
    progress: PlaybackProgress?,
    onPlay: () -> Unit,
    modifier: Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val number = "E%02d".format(episode.episodeNumber)
    val duration = episode.durationSeconds?.takeIf { it > 0 }?.let { movieTimeLabel(it * 1_000L) }
    Column(
        modifier.onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onPlay)
            .semantics { contentDescription = "Lire ${episodeLabel(episode)}" },
    ) {
        Box(
            Modifier.fillMaxWidth().height(139.dp)
                .border(3.dp, if (focused) CinemaFocus else Color.Transparent, RoundedCornerShape(14.dp))
                .padding(5.dp).clip(RoundedCornerShape(9.dp)).background(SurfaceHigh),
        ) {
            Text(number, Modifier.align(Alignment.Center).clearAndSetSemantics { }, style = MaterialTheme.typography.headlineMedium, color = TextSecondary)
            if (!episode.imageUrl.isNullOrBlank()) {
                AsyncImage(episode.imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize())
            }
            if (watched) {
                Text("✓  Vu", Modifier.padding(7.dp).background(Obsidian.copy(.86f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp), color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            }
            if (progress != null) MovieProgressLine(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(number, Modifier.clearAndSetSemantics { }, color = TextSecondary, style = MaterialTheme.typography.titleMedium)
            Text(title, Modifier.weight(1f, fill = false), color = if (focused) CinemaFocus else TextPrimary,
                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (duration != null) Text("·  $duration", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
