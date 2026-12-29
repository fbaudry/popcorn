package com.popcorn.live.ui.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(UnstableApi::class)
class PlayerTrackSelectionTest {
    @Test
    fun missingLanguageIsExplicitAndGenericFrenchStaysGeneric() {
        val unknown = Format.Builder().setSampleMimeType("audio/mp4a-latm").setLanguage("und").build()
        assertEquals("Piste 1 · Langue non précisée", playerTrackLabel(unknown, C.TRACK_TYPE_AUDIO, 1))
        val french = unknown.buildUpon().setLanguage("fr").build()
        assertEquals("Français", playerTrackLabel(french, C.TRACK_TYPE_AUDIO, 2))
    }

    @Test
    fun onlySupportedTracksAppearAndKeepTheRealActiveSelection() {
        val french = TrackGroup("french",
            Format.Builder().setSampleMimeType("audio/mp4a-latm").setLanguage("fre").setChannelCount(2).build())
        val english = TrackGroup("english",
            Format.Builder().setSampleMimeType("audio/mp4a-latm").setLanguage("eng").build())
        val tracks = Tracks(listOf(
            Tracks.Group(french, false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true)),
            Tracks.Group(english, false, intArrayOf(C.FORMAT_UNSUPPORTED_TYPE), booleanArrayOf(false)),
        ))
        val state = playerTrackSelectionState(tracks, TrackSelectionParameters.Builder().build())
        assertEquals(1, state.audio.size)
        assertEquals("Français · Stéréo", state.audio.single().label)
        assertTrue(state.audio.single().selected)
        assertTrue(state.hasAvailableTracks)
    }

    @Test
    fun explicitSubtitleDisableWinsOverAStaleTrackSelectedEvent() {
        val group = TrackGroup("text", Format.Builder().setSampleMimeType("text/vtt").setLanguage("fr").build())
        val tracks = Tracks(listOf(Tracks.Group(group, false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))))
        val enabled = playerTrackSelectionState(tracks, TrackSelectionParameters.Builder().build())
        val disabled = playerTrackSelectionState(tracks,
            TrackSelectionParameters.Builder().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build())
        assertFalse(enabled.subtitlesDisabled)
        assertTrue(enabled.subtitles.single().selected)
        assertTrue(disabled.subtitlesDisabled)
        assertFalse(disabled.subtitles.single().selected)
    }

    @Test
    fun labelsExplainAccessibilityAndDistinguishIdenticalLanguageTracks() {
        val subtitle = Format.Builder().setSampleMimeType("text/vtt").setLanguage("eng")
            .setSelectionFlags(C.SELECTION_FLAG_FORCED).setRoleFlags(C.ROLE_FLAG_CAPTION).build()
        assertEquals("Anglais · Forcés · Sourds et malentendants", playerTrackLabel(subtitle, C.TRACK_TYPE_TEXT, 1))
        val audio = Format.Builder().setSampleMimeType("audio/mp4a-latm").setLanguage("fra").build()
        val group = TrackGroup("audio", audio,
            audio.buildUpon().setAverageBitrate(256_000).build())
        val state = playerTrackSelectionState(
            Tracks(listOf(Tracks.Group(group, false, intArrayOf(C.FORMAT_HANDLED, C.FORMAT_HANDLED), booleanArrayOf(true, false)))),
            TrackSelectionParameters.Builder().build(),
        )
        assertEquals(listOf("Français · Piste 1", "Français · Piste 2"), state.audio.map { it.label })
        assertFalse(playerTrackSelectionState(Tracks.EMPTY, TrackSelectionParameters.Builder().build()).hasAvailableTracks)
    }
}
