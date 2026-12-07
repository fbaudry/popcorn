package com.popcorn.live.ui.live

import com.popcorn.live.catalog.LiveProgramme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveGuideScreenTest {
    @Test
    fun rowCoversTheWindowWithGapsAndClippedProgrammes() {
        val before = LiveProgramme("before", "Avant", null, 0L, 15L)
        val current = LiveProgramme("current", "En cours", null, 12L, 22L)
        val future = LiveProgramme("future", "À suivre", null, 26L, 50L)

        val slots = liveGuideSlots(listOf(future, before, current), 10L, 40L)

        assertEquals(
            listOf(
                LiveGuideSlot(10L, 15L, before),
                LiveGuideSlot(15L, 22L, current),
                LiveGuideSlot(22L, 26L, null),
                LiveGuideSlot(26L, 40L, future),
            ),
            slots,
        )
        assertEquals(current, slots.single { it.contains(15L) }.programme)
        assertTrue(slots.none { it.contains(40L) })
    }

    @Test
    fun channelWithoutAProgrammeKeepsOnePlayableSlot() {
        assertEquals(listOf(LiveGuideSlot(10L, 40L, null)), liveGuideSlots(emptyList(), 10L, 40L))
    }
}
