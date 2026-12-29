package com.popcorn.live.ui.live

import com.popcorn.live.catalog.LiveChannel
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
        assertEquals(25L, adjacentGuideTime(emptyList(), at = 25L, now = 20L, direction = 1))
    }

    @Test
    fun confirmingAnImmediateHorizontalMoveUsesTheNewProgramme() {
        val current = LiveProgramme("one", "En cours", null, 10L, 30L)
        val next = LiveProgramme("two", "À suivre", null, 30L, 50L)
        val schedule = listOf(current, next)
        val moved = adjacentGuideTime(schedule, at = 22L, now = 22L, direction = 1)

        assertEquals(next, guideDetailsAt(schedule, moved, now = 22L))
        assertEquals(null, guideDetailsAt(schedule, at = 22L, now = 22L))
        assertEquals(null, guideDetailsAt(schedule, at = 50L, now = 22L))
    }

    @Test
    fun movingAcrossAnEpgGapReturnsToTheLiveInstantAndStopsAtTheScheduleEnd() {
        val schedule = listOf(
            LiveProgramme("today", "En cours", null, 10L, 30L),
            LiveProgramme("later", "À suivre", null, 40L, 50L),
        )
        assertEquals(30L, adjacentGuideTime(schedule, at = 22L, now = 22L, direction = 1))
        assertEquals(40L, adjacentGuideTime(schedule, at = 30L, now = 22L, direction = 1))
        assertEquals(40L, adjacentGuideTime(schedule, at = 40L, now = 22L, direction = 1))
        assertEquals(22L, adjacentGuideTime(schedule, at = 30L, now = 22L, direction = -1))
    }

    @Test
    fun restoreFollowsTheStreamAfterReorderingOrItsNeighbourAfterRemoval() {
        val channels = listOf(
            LiveChannel(3, "C", "fr", null, "live", null, 0),
            LiveChannel(1, "A", "fr", null, "live", null, 1),
        )
        assertEquals(0, channels.liveRowIndex(streamId = 3, previousIndex = 2))
        assertEquals(1, channels.liveRowIndex(streamId = 2, previousIndex = 1))
        assertEquals(1, channels.liveRowIndex(streamId = 4, previousIndex = 3))
        assertEquals(-1, emptyList<LiveChannel>().liveRowIndex(streamId = 1, previousIndex = 0))
    }
}
