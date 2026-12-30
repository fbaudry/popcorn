package com.popcorn.live.ui.media

import org.junit.Assert.assertEquals
import org.junit.Test

class MovieCollectionTest {
    @Test
    fun scrollsOnlyWhenTheTargetLeavesTheWindowAndKeepsTheLastThreeRows() {
        assertEquals(0, collectionTopRow(11, 0, 0, 78_793))
        assertEquals(1, collectionTopRow(12, 0, 0, 78_793))
        assertEquals(1, collectionTopRow(6, 1, 0, 78_793))
        assertEquals(0, collectionTopRow(2, 1, 0, 78_793))
        assertEquals(19_696, collectionTopRow(78_792, 19_695, 78_680, 78_793))
        assertEquals(1, collectionTopRow(12, 13, 0, 13))
        assertEquals(0, collectionTopRow(0, 13, 0, 1))
    }

    @Test
    fun keepsAbsoluteRowsAsTheReaderPagesInEitherDirection() {
        assertEquals(12, collectionTopRow(55, 12, 40, 160))
        assertEquals(10, collectionTopRow(41, 12, 40, 160))
        assertEquals(3, collectionTopRow(13, 0, 12, 24))
    }
}
