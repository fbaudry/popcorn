package com.popcorn.live.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRemoteInputTest {
    @Test
    fun backRestoresEachPanelButtonBeforeHidingControlsAndLeavingPlayback() {
        val remote = LiveRemoteInputState()
        for ((panel, expectedFocus) in listOf(
            PlayerPanel.Source to PlayerControlsFocus.Source,
            PlayerPanel.Zapper to PlayerControlsFocus.Zapper,
            PlayerPanel.Tracks to PlayerControlsFocus.Tracks,
        )) {
            remote.showControls()
            remote.panel = panel

            assertTrue(remote.closePanel())
            assertEquals(PlayerPanel.Controls, remote.panel)
            assertEquals(expectedFocus, remote.controlsFocus)
            assertTrue(remote.closePanel())
            assertEquals(PlayerPanel.Hidden, remote.panel)
            assertFalse(remote.closePanel())
        }
    }

    @Test
    fun seekingUsesTheDraftDespitePlaybackProgressAndBackOnlyCancelsTheDraft() {
        val remote = LiveRemoteInputState()
        remote.showControls()

        remote.adjustSeek(10_000L, 75_000L, forward = true)
        assertEquals(40_000L, remote.seekDraftMillis)
        remote.adjustSeek(12_000L, 75_000L, forward = true)
        assertEquals(70_000L, remote.seekDraftMillis)
        remote.adjustSeek(12_000L, 75_000L, forward = true)
        assertEquals(75_000L, remote.seekDraftMillis)

        assertTrue(remote.closePanel())
        assertNull(remote.seekDraftMillis)
        assertEquals(PlayerPanel.Controls, remote.panel)

        remote.adjustSeek(13_000L, 75_000L, forward = false)
        assertEquals(0L, remote.seekDraftMillis)
    }
}
