package com.popcorn.live.ui.player

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(UnstableApi::class)
class PlayerAudioRendererTest {
    @Test
    fun nativeAudioHasPriorityAndFfmpegCanHandleStereoMp2() {
        val renderers = playbackRenderers(ApplicationProvider.getApplicationContext()).createRenderers(
            Handler(Looper.getMainLooper()),
            object : VideoRendererEventListener {},
            object : AudioRendererEventListener {},
            {},
            {},
        )
        try {
            val audio = renderers.filter { it.trackType == C.TRACK_TYPE_AUDIO }
            assertTrue(audio.first() is MediaCodecAudioRenderer)
            val ffmpeg = audio.filterIsInstance<FfmpegAudioRenderer>().single()
            val mp2 = Format.Builder()
                .setSampleMimeType(MimeTypes.AUDIO_MPEG_L2)
                .setChannelCount(2)
                .setSampleRate(48_000)
                .setAverageBitrate(384_000)
                .build()
            assertEquals(
                C.FORMAT_HANDLED,
                RendererCapabilities.getFormatSupport(ffmpeg.capabilities.supportsFormat(mp2)),
            )
        } finally {
            renderers.forEach { it.release() }
        }
    }
}
