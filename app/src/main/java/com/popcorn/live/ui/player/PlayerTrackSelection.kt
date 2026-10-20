package com.popcorn.live.ui.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.popcorn.live.ui.components.TvActionButton
import com.popcorn.live.ui.theme.ElectricCyan
import com.popcorn.live.ui.theme.Obsidian
import com.popcorn.live.ui.theme.TextPrimary
import com.popcorn.live.ui.theme.TextSecondary
import java.util.Locale

internal data class PlayerTrackOption(
    val key: String,
    val group: TrackGroup,
    val index: Int,
    val label: String,
    val selected: Boolean,
)

internal data class PlayerTrackSelectionState(
    val audio: List<PlayerTrackOption> = emptyList(),
    val subtitles: List<PlayerTrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = true,
) {
    val hasAvailableTracks: Boolean get() = audio.isNotEmpty() || subtitles.isNotEmpty()
}

@OptIn(UnstableApi::class)
internal fun playerTrackSelectionState(
    tracks: Tracks,
    parameters: TrackSelectionParameters,
): PlayerTrackSelectionState {
    fun options(type: Int): List<PlayerTrackOption> {
        val options = buildList {
            tracks.groups.forEachIndexed { groupIndex, group ->
                if (group.type == type) {
                    for (index in 0 until group.length) {
                        if (group.isTrackSupported(index)) add(PlayerTrackOption(
                            key = "$groupIndex:$index",
                            group = group.mediaTrackGroup,
                            index = index,
                            label = playerTrackLabel(group.getTrackFormat(index), type, size + 1),
                            selected = type !in parameters.disabledTrackTypes && group.isTrackSelected(index),
                        ))
                    }
                }
            }
        }
        val duplicates = options.groupingBy(PlayerTrackOption::label).eachCount()
        return options.mapIndexed { index, option ->
            if (duplicates.getValue(option.label) > 1) option.copy(label = "${option.label} · Piste ${index + 1}") else option
        }
    }
    val audio = options(C.TRACK_TYPE_AUDIO)
    val subtitles = options(C.TRACK_TYPE_TEXT)
    return PlayerTrackSelectionState(audio, subtitles, subtitles.none(PlayerTrackOption::selected))
}

@OptIn(UnstableApi::class)
internal fun Player.selectPlaybackTrack(option: PlayerTrackOption) {
    // The manifest may change while this panel is open. Ignore a choice that has disappeared.
    val currentGroup = currentTracks.groups.firstOrNull { it.mediaTrackGroup == option.group } ?: return
    if (option.index !in 0 until currentGroup.length || !currentGroup.isTrackSupported(option.index)) return
    trackSelectionParameters = trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(currentGroup.type, false)
        .setOverrideForType(TrackSelectionOverride(currentGroup.mediaTrackGroup, option.index))
        .build()
}

@OptIn(UnstableApi::class)
internal fun Player.disablePlaybackSubtitles() {
    trackSelectionParameters = trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        .build()
}

@OptIn(UnstableApi::class)
internal fun playerTrackLabel(format: Format, type: Int, number: Int): String {
    val rawLanguage = format.language?.trim()?.replace('_', '-')
        ?.takeUnless { it.isBlank() || it.equals("und", true) || it.equals("zxx", true) }
    val language = rawLanguage?.let { raw ->
        val parts = raw.split('-', limit = 2)
        val code = languageAliases[parts.first().lowercase(Locale.ROOT)] ?: parts.first()
        val tag = code + parts.getOrNull(1)?.let { "-$it" }.orEmpty()
        Locale.forLanguageTag(tag).getDisplayName(Locale.FRENCH)
            .takeIf(String::isNotBlank)?.replaceFirstChar(Char::titlecase)
    }
    val label = format.label?.trim()?.takeIf(String::isNotBlank)
    val names = listOfNotNull(language, label?.takeUnless { language != null && it.equals(language, true) })
    val name = names.joinToString(" · ").ifBlank { "Piste $number" }
    val detail = buildList {
        if (type == C.TRACK_TYPE_AUDIO) {
            when (format.channelCount) {
                1 -> add("Mono")
                2 -> add("Stéréo")
                in 3..Int.MAX_VALUE -> add("${format.channelCount} canaux")
            }
            if (format.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0) add("Audiodescription")
            if (format.roleFlags and C.ROLE_FLAG_COMMENTARY != 0) add("Commentaire")
        } else {
            if (format.selectionFlags and C.SELECTION_FLAG_FORCED != 0) add("Forcés")
            if (format.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND) != 0) {
                add("Sourds et malentendants")
            }
        }
    }
    return (listOf(name) + detail).joinToString(" · ")
}

@Composable
internal fun PlayerTrackSelectionPanel(
    state: PlayerTrackSelectionState,
    onTrackSelected: (PlayerTrackOption) -> Unit,
    onSubtitlesDisabled: () -> Unit,
    onBack: () -> Unit,
) {
    val backFocus = remember { FocusRequester() }
    val audioState = rememberLazyListState(initialFirstVisibleItemIndex = state.audio.indexOfFirst { it.selected }.coerceAtLeast(0))
    val subtitleState = rememberLazyListState(initialFirstVisibleItemIndex =
        if (state.subtitlesDisabled) 0 else state.subtitles.indexOfFirst { it.selected }.coerceAtLeast(0) + 1)
    LaunchedEffect(Unit) {
        withFrameNanos { }
        backFocus.requestFocus()
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(Obsidian.copy(alpha = 0.97f)).padding(30.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            TvActionButton("‹  Retour au lecteur", onBack, Modifier.focusRequester(backFocus))
            Text("Audio et sous-titres", color = TextPrimary, style = MaterialTheme.typography.headlineLarge)
        }
        Text("Les options disponibles dépendent du programme en cours.", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.weight(1f)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text("AUDIO", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(12.dp))
                if (state.audio.isEmpty()) {
                    Text("Aucune piste audio proposée.", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                } else LazyColumn(
                    state = audioState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(state.audio, key = PlayerTrackOption::key) { option ->
                        TrackSelectionButton(option, onTrackSelected)
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text("SOUS-TITRES", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    state = subtitleState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    item(key = "disabled") {
                        TvActionButton(
                            if (state.subtitlesDisabled) "✓  Désactivés" else "Désactivés",
                            onSubtitlesDisabled,
                            selected = state.subtitlesDisabled,
                            modifier = Modifier.fillMaxWidth(),
                            description = "Désactiver les sous-titres${if (state.subtitlesDisabled) ", sélectionné" else ""}",
                        )
                    }
                    items(state.subtitles, key = PlayerTrackOption::key) { option ->
                        TrackSelectionButton(option, onTrackSelected)
                    }
                    if (state.subtitles.isEmpty()) item {
                        Text("Aucun sous-titre proposé.", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackSelectionButton(option: PlayerTrackOption, onSelected: (PlayerTrackOption) -> Unit) {
    TvActionButton(
        label = if (option.selected) "✓  ${option.label}" else option.label,
        onClick = { onSelected(option) },
        selected = option.selected,
        modifier = Modifier.fillMaxWidth(),
        description = option.label + if (option.selected) ", sélectionné" else "",
    )
}

private val languageAliases = mapOf(
    "fra" to "fr", "fre" to "fr", "eng" to "en", "deu" to "de", "ger" to "de",
    "spa" to "es", "ita" to "it", "por" to "pt", "nld" to "nl", "dut" to "nl",
    "ara" to "ar", "tur" to "tr", "rus" to "ru", "pol" to "pl", "ukr" to "uk",
    "jpn" to "ja", "kor" to "ko", "zho" to "zh", "chi" to "zh",
)
