package com.popcorn.live.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaGridNavigationTest {
    @Test
    fun sixDownPressesFromPoster55ReachPoster85AndBack() {
        var index = 54
        repeat(6) { index = checkNotNull(verticalGridTarget(index, 5, 1200, down = true)) }
        assertEquals(84, index)
        repeat(6) { index = checkNotNull(verticalGridTarget(index, 5, 1200, down = false)) }
        assertEquals(54, index)
    }

    @Test
    fun usesActualColumnCountForBothDirections() {
        for (columns in 1..8) {
            for (index in 0 until columns) {
                val below = verticalGridTarget(index, columns, 40, down = true)
                assertEquals(index + columns, below)
                assertEquals(index, verticalGridTarget(checkNotNull(below), columns, 40, down = false))
            }
        }
    }

    @Test
    fun incompleteFinalRowUsesLastAvailablePosterWithoutWrapping() {
        assertEquals(11, verticalGridTarget(9, 5, 12, down = true))
        assertEquals(10, verticalGridTarget(5, 5, 12, down = true))
        assertNull(verticalGridTarget(10, 5, 12, down = true))
    }

    @Test
    fun leavesGridEdgesAndStalePositionsToDefaultNavigation() {
        assertNull(verticalGridTarget(4, 5, 12, down = false))
        assertNull(verticalGridTarget(39, 5, 40, down = true))
        assertNull(verticalGridTarget(5, 5, 5, down = false))
        assertNull(verticalGridTarget(0, 0, 0, down = true))
    }
}
