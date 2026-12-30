package com.popcorn.live.ui.live

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelVariant
import com.popcorn.live.ui.onboarding.Premiere
import com.popcorn.live.ui.onboarding.viewerStations
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerStationsTest {
    private val channels = (1..9).map { LiveChannel(it, "Station $it", "news", null, "live", null, it) }
    private val variants = listOf(LiveChannelVariant(channels[1], "HD"), LiveChannelVariant(channels[0], "SD"))
    private val state = LiveUiState(
        allChannels = channels.drop(1),
        channelsById = channels.associateBy { it.streamId },
        sourcesByStreamId = mapOf(1 to variants, 2 to variants),
        lastLiveChannel = channels[0],
        nationalChannels = channels.slice(1..4),
    )

    @Test
    fun lastPlayedWinsOnReturnAndFirstPinWinsImmediatelyAfterSetup() {
        val viewer = Premiere(channels = listOf(99, 9, 2, 8))
        val recent = listOf(7, 6)
        fun shortcuts(first: Boolean) = viewerStations(state, recent, viewer, emptyList(), pinsFirst = first)
            .map { it.streamId }

        assertEquals(listOf(9, 1, 8, 3), shortcuts(true))
        assertEquals(listOf(1, 9, 8, 3), shortcuts(false))
        val sameStation = viewer.copy(channels = listOf(2))
        assertEquals(listOf(2, 3, 4, 5), viewerStations(state, recent, sameStation, emptyList(), true).map { it.streamId })
    }

    @Test
    fun fillsMissingNationalStationsFromSessionThenCatalogWithoutRepeatingAQuality() {
        val withoutCountry = state.copy(nationalChannels = emptyList())
        val result = viewerStations(withoutCountry, listOf(2, 7), null, listOf(channels[8]))
        assertEquals(listOf(1, 7, 9, 3), result.map { it.streamId })
        assertEquals(emptyList<LiveChannel>(), viewerStations(LiveUiState(), emptyList(), null, emptyList()))
    }
}
