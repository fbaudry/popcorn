package com.popcorn.live.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.components.catalogScrollIndicator
import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.theme.CinemaFocus
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import com.popcorn.live.user.PlaybackProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@Composable
internal fun MovieVersionMenu(
    movie: MediaItem,
    versions: List<MediaItem>,
    versionProgress: Map<String, PlaybackProgress>,
    onSelect: (MediaItem) -> Unit,
    onBack: () -> Unit,
    selectedId: Int? = null,
    backdropUrl: String? = null,
    loadFocusDetails: suspend (MediaItem) -> MediaFocusDetails?,
) {
    BackHandler(onBack = onBack)
    val ids = versions.map { it.id }
    // Pick a default only on entry. Late progress updates must not move the remote's focus.
    val initial = remember(ids, selectedId) { movieVersionIndex(versions, versionProgress, selectedId) }
    var index by remember(ids, selectedId) { mutableIntStateOf(initial) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (initial - 3).coerceAtLeast(0))
    val rowFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(ids, selectedId) {
        if (initial < 0) {
            backFocus.requestFocus()
            return@LaunchedEffect
        }
        snapshotFlow { state.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        if (state.layoutInfo.visibleItemsInfo.none { it.key == ids[initial] }) state.scrollToItem(initial)
        withFrameNanos { }
        rowFocus.requestFocus()
    }
    val focused = versions.getOrNull(index) ?: movie
    val card = rememberLoadedMediaCard(MediaKind.Movies, focused.id, null)
    val knownBackdrop = backdropUrl?.takeIf { focused.id == movie.id }
    val details = key(focused.id) {
        produceState<MediaFocusDetails?>(null, card.isLoading, knownBackdrop) {
            if (knownBackdrop == null && !card.isLoading) {
                delay(280)
                value = loadFocusDetails(card.item ?: focused)
            }
        }.value
    }
    val presentations = remember(versions) { versions.map { mediaTitlePresentation(it.name, it.releaseDate) } }
    val occurrences = remember(presentations) { presentations.groupingBy { it }.eachCount() }
    Box(Modifier.fillMaxSize()) {
        MovieArtwork(
            knownBackdrop ?: details?.backdropUrl,
            card.item?.posterUrl ?: focused.posterUrl ?: movie.posterUrl?.takeIf { focused.id == movie.id },
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(0f to Obsidian, .39f to Obsidian.copy(alpha = .84f), .68f to Color.Transparent),
            ),
        )
        Column(
            Modifier.fillMaxHeight().padding(horizontal = 68.dp, vertical = 36.dp).fillMaxWidth(.49f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                MovieAction(
                    "Retour", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onBack,
                    Modifier.focusRequester(backFocus).focusProperties {
                        if (versions.isNotEmpty()) down = rowFocus
                    },
                )
                Text(
                    mediaTitlePresentation(movie.name, movie.releaseDate).movieTitleWithoutYear(), Modifier.weight(1f, fill = false),
                    color = TextPrimary, style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("·   ${versions.size} fiches", color = TextSecondary, style = MaterialTheme.typography.titleMedium)
            }
            Text("Choisis une version", color = TextPrimary, style = MaterialTheme.typography.displayMedium)
            Text(
                "Le catalogue indique les versions.\nLe lecteur vérifie les pistes audio.",
                color = TextSecondary, style = MaterialTheme.typography.bodyLarge,
            )
            LazyColumn(
                state = state,
                modifier = Modifier.weight(1f).fillMaxWidth().catalogScrollIndicator(state).padding(end = 22.dp),
            ) {
                itemsIndexed(versions, key = { _, item -> item.id }) { i, item ->
                    val presentation = presentations[i]
                    val dub = movieDubLabel(presentation.versionLabels)
                    val year = catalogReleaseYear(item.releaseDate)
                    val title = dub ?: presentation.title
                    val resume = item.movieResume(versionProgress[item.id.toString()])
                    val tags = listOfNotNull(year) + presentation.versionLabels
                    val undated = year == null && !titleYear.containsMatchIn(presentation.title) &&
                        !bareTitleYear.containsMatchIn(presentation.title)
                    val description = tags.joinToString("  ·  ").ifBlank { "Version non précisée" }
                    var hasFocus by remember { mutableStateOf(false) }
                    if (presentation.versionLabels.isEmpty() && i > 0 && presentations[i - 1].versionLabels.isNotEmpty()) {
                        Text(
                            "Autres fiches du même nom", color = TextPrimary, style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 69.dp)
                            .then(if (index == i) Modifier.focusRequester(rowFocus) else Modifier)
                            .focusProperties { if (i == 0) up = backFocus }
                            .onFocusChanged {
                                hasFocus = it.isFocused
                                if (it.isFocused) index = i
                            }
                            .clickable(
                                interactionSource = null, indication = null, role = Role.Button,
                                onClickLabel = "Ouvrir la fiche",
                            ) { onSelect(item) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Spacer(Modifier.size(4.dp, 42.dp).background(if (hasFocus) CinemaFocus else Color.Transparent, CircleShape))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (presentation.versionLabels.isEmpty() || occurrences.getValue(presentation) > 1) "$title  ·  Fiche ${i + 1}" else title,
                                color = if (hasFocus) CinemaFocus else TextPrimary,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = if (hasFocus) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (undated) "$description  ·  Année non précisée" else description,
                                color = TextSecondary, style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (resume != null) {
                            Text(
                                "Reprise à ${movieTimeLabel(resume.positionMillis)}", color = CinemaFocus,
                                style = MaterialTheme.typography.titleMedium, maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            MovieOpenHint("Ouvrir la fiche")
        }
    }
}
