package com.popcorn.live.ui.player

import androidx.annotation.OptIn
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.popcorn.live.ui.onboarding.Premiere
import java.util.Locale

internal val LocalPremiere = staticCompositionLocalOf<Premiere?> { null }

internal data class PremiereAudio(
    val language: String?,
    val label: String?,
) {
    val code = language.orEmpty().lowercase(Locale.ROOT).replace('_', '-')
    val original = label?.let { originalLabel.containsMatchIn(it) } == true
    val french = code.substringBefore('-') in setOf("fr", "fra", "fre")
    val english = code.substringBefore('-') in setOf("en", "eng")

    private companion object {
        val originalLabel = Regex("(?i)\\b(vo|vost|originale?|version originale)\\b")
    }
}

internal data class TrackChoice(val audio: Int? = null, val frenchText: Boolean = false, val ask: Boolean = false)

internal fun choosePremiereTrack(tracks: List<PremiereAudio>, priority: Int, fallback: Int): TrackChoice {
    if (tracks.isEmpty() || priority == 4) return TrackChoice()
    fun find(predicate: (PremiereAudio) -> Boolean) = tracks.indexOfFirst(predicate).takeIf { it >= 0 }
    val requested = when (priority) {
        0 -> find { it.code == "fr-fr" || it.label?.contains("VFF", true) == true }
            ?: find { it.french && it.code != "fr-ca" && it.label?.contains("VFQ", true) != true }
        1 -> find { it.code == "fr-ca" || it.label?.contains("VFQ", true) == true }
        2 -> find { it.original }
        3 -> find { it.english }
        else -> null
    }
    if (requested != null) return TrackChoice(requested)
    return when (fallback) {
        0 -> TrackChoice(find { it.original }, frenchText = true)
        1 -> TrackChoice(find { it.french })
        2 -> TrackChoice(find { it.original })
        else -> TrackChoice(ask = tracks.size > 1)
    }
}

@OptIn(UnstableApi::class)
internal fun Player.setPremiereQuality(choice: Int) {
    val parameters = trackSelectionParameters.buildUpon()
    when (choice) {
        0 -> parameters.setForceHighestSupportedBitrate(true)
        1 -> parameters.setMaxVideoSize(3840, 2160).setForceHighestSupportedBitrate(true)
        2 -> parameters.setMaxVideoSize(1920, 1080)
        3 -> parameters.setMaxVideoSize(1280, 720)
        else -> return
    }
    trackSelectionParameters = parameters.build()
}

@OptIn(UnstableApi::class)
internal fun Player.applyPremiereAudio(options: PlayerTrackSelectionState, prefs: List<Int>): Boolean {
    fun PlayerTrackOption.audio(): PremiereAudio {
        val format = group.getFormat(index)
        return PremiereAudio(format.language, format.label)
    }
    val choice = choosePremiereTrack(options.audio.map { it.audio() }, prefs[2], prefs[3])
    choice.audio?.let { index -> options.audio[index].takeUnless { it.selected }?.let(::selectPlaybackTrack) }
    if (choice.frenchText) {
        options.subtitles.firstOrNull { it.audio().french }?.let(::selectPlaybackTrack)
    }
    return choice.ask
}
