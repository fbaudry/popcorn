package com.popcorn.live.ui.live

import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveGridTest {
    @Test
    fun crossingTheViewportKeepsTheColumnAndScrollsOneLine() {
        // From channel 10 to channel 14, then back from channel 6 to channel 2.
        assertEquals(13, liveGridVerticalTarget(9, 21, Key.DirectionDown))
        assertEquals(4, liveGridStart(index = 13, firstVisible = 0, rows = 3, sports = false))
        assertEquals(1, liveGridVerticalTarget(5, 21, Key.DirectionUp))
        assertEquals(0, liveGridStart(index = 1, firstVisible = 4, rows = 3, sports = false))
    }

    @Test
    fun partialLastRowStopsAtItsLastChannelAndNeverWraps() {
        assertEquals(17, liveGridVerticalTarget(15, 18, Key.DirectionDown))
        assertEquals(16, liveGridVerticalTarget(16, 18, Key.DirectionDown))
        assertEquals(17, liveGridVerticalTarget(17, 18, Key.DirectionDown))
        assertEquals(13, liveGridVerticalTarget(17, 18, Key.DirectionUp))
        assertEquals(0, liveGridVerticalTarget(0, 1, Key.DirectionDown))
    }

    @Test
    fun sportsHeaderOffsetsTheGridButDoesNotCountAsAChannel() {
        assertEquals(5, liveGridStart(index = 11, firstVisible = 1, rows = 2, sports = true))
        assertEquals(1, liveGridStart(index = 3, firstVisible = 5, rows = 2, sports = true))
        assertNull(liveGridVerticalTarget(3, 18, Key.DirectionUp))
        assertNull(liveGridVerticalTarget(3, 18, Key.DirectionRight))
    }
}
