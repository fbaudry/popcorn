package com.popcorn.live.ui.live

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.ui.components.channelMonogram
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelLogoTest {
    @Test
    fun triesTheSelectedFeedFirstThenEachDistinctLogoFromTheSameStation() {
        val hd = LiveChannel(7, "France 24", "info", "hd.png", "live", null, 0)
        val sources = listOf(
            LiveChannelVariant(hd, "HD"),
            LiveChannelVariant(hd.copy(streamId = 8, streamIcon = " sd.png "), "SD"),
            LiveChannelVariant(hd.copy(streamId = 9, streamIcon = " "), "Secours"),
        )
        assertEquals(listOf("sd.png", "hd.png"), channelLogoUrls("sd.png", sources))
        assertEquals(listOf("hd.png", "sd.png"), channelLogoUrls(null, sources))
        assertEquals(emptyList<String>(), channelLogoUrls(" ", emptyList()))
    }

    @Test
    fun channelMarksIgnoreQualityButKeepStationNumbersAndTimeShifts() {
        assertEquals("TF1", channelMonogram("FR| TF1 FHD"))
        assertEquals("TF1+1", channelMonogram("TF1 +1 HD"))
        assertEquals("F24", channelMonogram("France 24"))
        assertEquals("C+K", channelMonogram("Canal+ Kids"))
        assertEquals("CN", channelMonogram("Cartoon Network"))
        assertEquals("C+12", channelMonogram("Canal+ Live 12 HD"))
        assertEquals("BOI", channelMonogram("Boing"))
        assertEquals("BOO", channelMonogram("Boomerang"))
        assertEquals("TV", channelMonogram("—"))
    }
}
