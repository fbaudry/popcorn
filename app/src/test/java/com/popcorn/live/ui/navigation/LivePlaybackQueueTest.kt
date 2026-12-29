package com.popcorn.live.ui.navigation

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.ui.live.LiveUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class LivePlaybackQueueTest {
    private val hd = LiveChannel(12, "A", "fr", null, "live", null, 0)
    private val uhd = hd.copy(streamId = 15, name = "A 4K")
    private val other = hd.copy(streamId = 41, name = "B")
    private val sources = listOf(LiveChannelVariant(hd, "HD"), LiveChannelVariant(uhd, "4K"))

    @Test
    fun aSingleFavoriteOrGlobalSearchCanZapOutsideTheResults() {
        val state = LiveUiState(
            visibleChannels = listOf(other),
            allChannels = listOf(hd, other),
            sourcesByStreamId = mapOf(12 to sources, 15 to sources),
        )
        assertEquals(listOf(hd, other), state.playbackQueue(other, global = false))
        assertEquals(listOf(uhd.copy(name = "A"), other), state.playbackQueue(uhd, global = true))
    }

    @Test
    fun changesSourceInPlaceWithoutLosingTheBouquetOrDuplicatingStreams() {
        val local = listOf(other, hd)
        val state = LiveUiState(
            visibleChannels = local,
            allChannels = listOf(hd, other, hd.copy(streamId = 52)),
            sourcesByStreamId = mapOf(12 to sources, 15 to sources),
        )
        assertEquals(listOf(other, uhd.copy(name = "A")), state.playbackQueue(uhd, global = false))
        assertEquals(listOf(other, hd), (local + uhd).withLiveSource(15, hd))
        assertEquals(state.allChannels, state.playbackQueue(hd, global = true))
    }
}
