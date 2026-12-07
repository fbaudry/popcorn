package com.popcorn.live.ui.live

import androidx.compose.ui.geometry.Rect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.Player
import com.popcorn.live.config.LivePreviewMode
import com.popcorn.live.ui.player.PlaybackUrls
import com.popcorn.live.ui.player.PlayerContent
import com.popcorn.live.ui.player.SelectedPlayback
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LivePreviewPlaybackTest {
    private val request = LivePreviewRequest(42, "France 24", Rect.Zero, Rect.Zero)
    private val urls = PlaybackUrls("https://example.invalid/42.m3u8")
    private val selection = SelectedPlayback(
        content = PlayerContent("live-42-1", "France 24", null, "LIVE"),
        urls = urls,
        liveChannelId = 42,
    )

    @Test
    fun promotionKeepsTheRunningPlayer() {
        val running = RecordingPreviewPlayer(Player.STATE_READY)
        val preview = LivePreviewPlayback(request, running.player, urls, LivePreviewMode.WithSound)

        preview.promote(selection)

        assertSame(running.player, preview.player)
        assertEquals("live-42-1", preview.fullscreenKey)
        assertNull(running.audioFocus)
        assertNull(running.volume)
    }

    @Test
    fun mutedPreviewRestoresSoundDuringPromotion() {
        val buffering = RecordingPreviewPlayer(Player.STATE_BUFFERING)
        val preview = LivePreviewPlayback(request, buffering.player, urls, LivePreviewMode.Muted)

        preview.promote(selection)

        assertSame(buffering.player, preview.player)
        assertEquals("live-42-1", preview.fullscreenKey)
        assertEquals(AudioAttributes.DEFAULT to true, buffering.audioFocus)
        assertEquals(1f, buffering.volume)
    }

    @Test
    fun promotionIgnoresTheWrongStreamAndAnEndedPreview() {
        val running = RecordingPreviewPlayer(Player.STATE_READY)
        val preview = LivePreviewPlayback(request, running.player, urls, LivePreviewMode.WithSound)
        val ended = LivePreviewPlayback(
            request,
            RecordingPreviewPlayer(Player.STATE_ENDED).player,
            urls,
            LivePreviewMode.WithSound,
        )

        preview.promote(selection.copy(liveChannelId = 43))
        assertNull(preview.fullscreenKey)
        preview.promote(selection.copy(urls = PlaybackUrls("https://example.invalid/other.m3u8")))
        assertNull(preview.fullscreenKey)
        ended.promote(selection)
        assertNull(ended.fullscreenKey)
    }
}

private class RecordingPreviewPlayer(playbackState: Int) {
    var audioFocus: Pair<AudioAttributes, Boolean>? = null
        private set
    var volume: Float? = null
        private set

    val player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, arguments ->
        when (method.name) {
            "getPlaybackState" -> playbackState
            "getPlayerError" -> null
            "getAudioAttributes" -> AudioAttributes.DEFAULT
            "setAudioAttributes" -> {
                audioFocus = (arguments[0] as AudioAttributes) to (arguments[1] as Boolean)
                null
            }
            "setVolume" -> {
                volume = arguments[0] as Float
                null
            }
            else -> error("Unexpected player command during fullscreen promotion: ${method.name}")
        }
    } as Player
}
