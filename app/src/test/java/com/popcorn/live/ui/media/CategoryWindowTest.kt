package com.popcorn.live.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryWindowTest {
    @Test
    fun lastCategoryRemainsVisibleEvenWithOnlyFiveRowsOnScreen() {
        assertEquals(7, categoryWindow(11, 12, 5))
        for (size in listOf(1, 5, 12, 365)) {
            for (capacity in 1..13) {
                for (index in 0 until size) {
                    val top = categoryWindow(index, size, capacity)
                    assertTrue(index in top until top + capacity)
                    assertTrue(top in 0..(size - capacity).coerceAtLeast(0))
                }
            }
        }
    }
}
