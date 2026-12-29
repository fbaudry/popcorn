package com.popcorn.live.ui.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.popcorn.live.ui.components.ChannelLogo
import com.popcorn.live.ui.theme.CinemaFocus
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
    val name = names.joinToString(" · ").ifBlank { "Piste $number · Langue non précisée" }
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
    speedPlayer: Player? = null,
) {
    val initialFocus = remember { FocusRequester() }
    val audio = state.audio.firstOrNull { it.selected } ?: state.audio.firstOrNull()
    LaunchedEffect(Unit) {
        withFrameNanos { }
        initialFocus.requestFocus()
    }
    Column(Modifier.playerPanel(left = true)) {
        Column(Modifier.fillMaxWidth(.69f).verticalScroll(rememberScrollState())) {
            TrackHeading("AUDIO")
            if (state.audio.isEmpty()) {
                Text("Aucune piste audio proposée.", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
            }
            state.audio.forEach { option ->
                key(option.key) {
                    TrackRow(
                        option.label, option.selected,
                        if (option == audio) Modifier.focusRequester(initialFocus) else Modifier,
                    ) { onTrackSelected(option) }
                }
            }
            TrackHeading("SOUS-TITRES")
            TrackRow(
                "Désactivés", state.subtitlesDisabled,
                if (audio == null && state.subtitlesDisabled) Modifier.focusRequester(initialFocus) else Modifier,
                onClick = onSubtitlesDisabled,
            )
            state.subtitles.forEach { option ->
                key(option.key) {
                    TrackRow(
                        option.label, option.selected,
                        if (audio == null && option.selected) Modifier.focusRequester(initialFocus) else Modifier,
                    ) { onTrackSelected(option) }
                }
            }
            if (state.subtitles.isEmpty()) {
                Text("Aucun sous-titre proposé.", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
            }
            if (speedPlayer != null && speedPlayer.isCommandAvailable(Player.COMMAND_SET_SPEED_AND_PITCH)) {
                var speed by remember(speedPlayer) { mutableFloatStateOf(speedPlayer.playbackParameters.speed) }
                TrackHeading("VITESSE")
                for (rate in listOf(.25f, .5f, .75f, 1f, 1.25f, 1.5f, 2f)) {
                    val label = if (rate == 1f) "Normale" else rate.toString().replace('.', ',') + " ×"
                    TrackRow(label, rate == speed) {
                        speedPlayer.setPlaybackSpeed(rate)
                        speed = rate
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrackHeading(title: String) {
    Text(
        title, Modifier.padding(start = 16.dp, top = 26.dp, bottom = 9.dp),
        color = TextSecondary, style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
internal fun TrackRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    channel: LiveZapChannel? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val color = if (focused) CinemaFocus else TextPrimary
    Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp).onFocusChanged { focused = it.isFocused }
            .semantics { selected = checked }
            .clickable(role = Role.Button, indication = null, interactionSource = null, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.size(4.dp, 26.dp).background(if (focused) CinemaFocus else Color.Transparent, CircleShape))
        if (channel != null) {
            ChannelLogo(channel.title, channel.logoUrl, modifier = Modifier.size(39.dp), contentPadding = 3.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                label, color = color, style = MaterialTheme.typography.headlineSmall,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            channel?.programme?.let {
                Text(it, color = TextSecondary, style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = if (checked) CinemaFocus else Color.Transparent)
    }
}

private val languageAliases = mapOf(
    "fra" to "fr", "fre" to "fr", "eng" to "en", "deu" to "de", "ger" to "de",
    "spa" to "es", "ita" to "it", "por" to "pt", "nld" to "nl", "dut" to "nl",
    "ara" to "ar", "tur" to "tr", "rus" to "ru", "pol" to "pl", "ukr" to "uk",
    "jpn" to "ja", "kor" to "ko", "zho" to "zh", "chi" to "zh",
)
