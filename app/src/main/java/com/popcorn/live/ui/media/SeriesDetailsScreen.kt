package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.SeriesEpisode
import com.popcorn.live.ui.components.CatalogSearchKind
import com.popcorn.live.ui.navigation.catalogMetadataLabel
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary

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
    val presentation = remember(series.name, releaseDate) { mediaTitlePresentation(series.name, releaseDate) }
    val plot = (details?.plot ?: series.plot)?.takeIf(String::isNotBlank)
    val primary = viewing.primaryEpisode
    val resume = primary?.let { viewing.progressByEpisodeId[it.id] }
    val play = remember { FocusRequester() }
    val info = remember { FocusRequester() }
    val seasonFocus = remember { FocusRequester() }
    val episodeFocus = remember { FocusRequester() }
    val states = rememberSaveableStateHolder()
    var showInfo by rememberSaveable { mutableStateOf(false) }
    var returning by remember { mutableStateOf(state.lastPlayedEpisodeId) }
    val grouped = remember(viewing.episodes) { viewing.episodes.groupBy { it.season } }
    val seasons = remember(grouped) { grouped.keys.toList() }
    var browsing by rememberSaveable { mutableStateOf<Int?>(null) }
    val season = browsing?.takeIf { it in grouped } ?: viewing.selectedSeason
    val episodes = grouped[season].orEmpty()
    val ready = !state.isLoadingDetails && state.detailsError == null && details != null && episodes.isNotEmpty()
    val metadata = listOfNotNull(
        catalogMetadataLabel(releaseDate, details?.rating ?: series.rating).takeIf(String::isNotBlank),
        seasons.size.takeIf { it > 0 }?.let { if (it == 1) "1 saison" else "$it saisons" },
        (details?.genre ?: series.genre)?.takeIf(String::isNotBlank),
        presentation.movieEditionLabel(),
    ).joinToString("   •   ")
    var selectedIndex by remember(season) { mutableIntStateOf(-1) }
    val selectedEpisode = episodes.getOrNull(selectedIndex)
    val story = remember(ready, state.isLoadingDetails, state.detailsError, selectedEpisode, presentation.title, plot) {
        when {
            state.detailsError != null -> state.detailsError
            !ready && !state.isLoadingDetails -> "Aucun épisode disponible pour cette série."
            else -> selectedEpisode?.let { "${episodeLabel(it)}   ·   ${episodeDisplayTitle(presentation.title, it)}" } ?: plot
        }
    }

    BackHandler { if (showInfo) { showInfo = false; info.requestFocus() } else onBack() }
    LaunchedEffect(Unit) {
        if (ready && returning != null) episodeFocus.requestFocus() else play.requestFocus()
    }
    DetailSurface(
        CatalogSearchKind.Series, presentation.title, metadata, story, details?.backdropUrl, details?.coverUrl ?: series.posterUrl,
        play, seasonFocus.takeIf { ready },
        actions = { lens ->
            MovieAction(
                when {
                    state.isLoadingDetails -> "Chargement des épisodes…"
                    ready && primary != null -> {
                        val verb = when {
                            resume != null -> "Reprendre"
                            viewing.allWatched -> "Revoir"
                            else -> "Regarder"
                        }
                        "$verb S${primary.season} E${primary.episodeNumber}"
                    }
                    else -> "Réessayer"
                },
                if (ready) Icons.Rounded.PlayArrow else Icons.Rounded.Refresh,
                {
                    if (ready && primary != null) onEpisodeSelected(series, primary, false)
                    else if (!state.isLoadingDetails) onRetry()
                },
                Modifier.focusRequester(play).focusProperties { left = lens }, primary = ready, progress = resume,
            )
            if (resume != null) {
                MovieAction("Depuis le début", Icons.Rounded.Refresh, { onEpisodeSelected(series, primary, true) })
            }
            val favorite = series.id in state.favoriteItemIds
            MovieAction(
                if (favorite) "Dans ma liste" else "Ma liste", if (favorite) Icons.Rounded.Check else Icons.Rounded.Add,
                { onFavoriteToggled(series) }, description = if (favorite) "Retirer de ma liste" else "Ajouter à ma liste",
            )
            MovieAction("Détails", Icons.Rounded.Info, { showInfo = true }, Modifier.focusRequester(info))
        },
    ) {
        if (ready && season != null) {
            var firstSeason by remember { mutableStateOf(true) }
            Column {
                DetailRailHeading("Épisodes", detailCount(selectedIndex, episodes.size, "épisode")) {
                    Seasons(seasons, season, seasonFocus, play, episodeFocus) {
                        browsing = it
                        firstSeason = false
                        returning = null
                        onSeasonSelected(it)
                    }
                }
                states.SaveableStateProvider(season) {
                    key(season) {
                        SeriesEpisodes(
                            presentation.title, viewing, episodes, seasonFocus, episodeFocus, returning,
                            animate = !firstSeason,
                            onEpisodeFocused = {
                                selectedIndex = it
                                if (it >= 0) returning = null
                            },
                            onPlay = { onEpisodeSelected(series, it, false) },
                            onWatchedChanged = onWatchedChanged,
                        )
                    }
                }
            }
        }
    }
    if (showInfo) {
        MediaSynopsis(presentation.title, plot, { showInfo = false; info.requestFocus() }, metadata = metadata)
    }
}

@Composable
private fun Seasons(
    seasons: List<Int>,
    season: Int,
    focus: FocusRequester,
    play: FocusRequester,
    episodes: FocusRequester,
    select: (Int) -> Unit,
) {
    val selectedIndex = seasons.indexOf(season).coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 3).coerceAtLeast(0))
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        items(seasons, key = { it }) { number ->
            val current = number == season
            var focused by remember { mutableStateOf(false) }
            val zoom = animateFloatAsState(if (focused) 1.026f else 1f, tween(280, easing = detailsEase), label = "season")
            Text(
                seasonLabel(number),
                (if (current) Modifier.focusRequester(focus) else Modifier)
                    .focusProperties { up = play; down = episodes }
                    .onFocusChanged {
                        focused = it.isFocused
                        if (focused && !current) select(number)
                    }
                    .clickable(interactionSource = null, indication = null, role = Role.Tab) {
                        if (current) episodes.requestFocus() else select(number)
                    }.semantics { selected = current }
                    .graphicsLayer { scaleX = zoom.value; scaleY = scaleX }
                    .background(when {
                        focused -> Color(0xFFFBFCFF)
                        current -> Color(0xFF353D4B)
                        else -> Color.White.copy(.07f)
                    }, RoundedCornerShape(9.dp)).padding(horizontal = 15.dp, vertical = 7.dp),
                fontSize = 19.sp, maxLines = 1, fontWeight = FontWeight.Medium,
                color = if (focused) Color(0xFF0A1018) else if (current) TextPrimary else TextSecondary,
            )
        }
    }
}

@Composable
private fun SeriesEpisodes(
    seriesTitle: String,
    viewing: SeriesViewingState,
    episodes: List<SeriesEpisode>,
    seasonFocus: FocusRequester,
    episodeFocus: FocusRequester,
    returning: String?,
    animate: Boolean,
    onEpisodeFocused: (Int) -> Unit,
    onPlay: (SeriesEpisode) -> Unit,
    onWatchedChanged: (String, Boolean) -> Unit,
) {
    var savedId by rememberSaveable { mutableStateOf<String?>(null) }
    var savedIndex by rememberSaveable { mutableIntStateOf(0) }
    val initial = remember(episodes) {
        episodeFocusIndex(episodes, viewing.primaryEpisode?.id, viewing.watchedEpisodeIds, returning ?: savedId, savedIndex)
    }
    val watchedFocus = remember { FocusRequester() }
    val entry = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(entry) {
        if (animate) entry.animateTo(1f, tween(235, easing = CubicBezierEasing(0f, 0f, .58f, 1f)))
    }
    var railActive by remember { mutableStateOf(false) }
    var actionActive by remember { mutableStateOf(false) }
    DetailRail(
        episodes.size, initial, episodeFocus, seasonFocus, watchedFocus,
        Modifier.graphicsLayer {
            alpha = .18f + .82f * entry.value
            translationY = 8.45.dp.toPx() * (1f - entry.value)
        },
        onSelection = { index, focused ->
            railActive = focused
            if (focused) {
                savedIndex = index
                savedId = episodes[index].id
            }
            onEpisodeFocused(if (focused) index else -1)
        },
        onOpen = { onPlay(episodes[it]) },
    ) { index, focused, click ->
        val item = episodes[index]
        val watched = item.id in viewing.watchedEpisodeIds
        val progress = viewing.progressByEpisodeId[item.id]
        val title = remember(item, seriesTitle) { episodeDisplayTitle(seriesTitle, item) }
        val badge = listOfNotNull(if (watched) "✓" else null,
            item.durationSeconds?.takeIf { it > 0L }?.let { "${((it + 30) / 60).coerceAtLeast(1)} min" })
            .joinToString(" ").ifBlank { null }
        DetailCover("${item.episodeNumber}. $title",
            progress?.let(::remainingLabel) ?: if (watched) "Déjà vu" else "Regarder",
            item.imageUrl, focused, click, badge, progress)
    }
    val episode = episodes[savedIndex.coerceIn(episodes.indices)]
    val watched = episode.id in viewing.watchedEpisodeIds
    val label = if (watched) "Marquer non vu" else "Marquer vu"
    Row(Modifier.fillMaxWidth().padding(horizontal = 56.dp).height(43.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            if (actionActive) label else if (railActive) "↓  $label" else "",
            Modifier.focusRequester(watchedFocus).focusProperties {
                up = episodeFocus
                down = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }.onFocusChanged { actionActive = it.isFocused }
                .clickable(interactionSource = null, indication = null, role = Role.Button) {
                    onWatchedChanged(episode.id, !watched)
                }.background(if (actionActive) TextPrimary else Color.Transparent, RoundedCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            color = if (actionActive) Color(0xFF101419) else TextSecondary, fontSize = 18.sp,
        )
        if (actionActive) {
            val position = viewing.progressByEpisodeId[episode.id]?.positionMillis
            val warning = if (!watched && position != null) "   ·   La reprise à ${movieTimeLabel(position)} sera effacée." else ""
            Text(episodeLabel(episode) + warning, color = TextSecondary, fontSize = 18.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
