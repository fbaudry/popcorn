package com.popcorn.live.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogCategoryVisibilityTest {
    @Test
    fun `reveals a category clipped at the top without moving it farther`() {
        assertEquals(-8, scrollDelta(itemOffset = -8))
    }

    @Test
    fun `reveals a category clipped at the bottom without moving it farther`() {
        assertEquals(6, scrollDelta(itemOffset = 70))
    }

    @Test
    fun `leaves a fully visible category in place even if its heading is clipped`() {
        assertEquals(0, scrollDelta(itemOffset = -28, headingSize = 28))
        assertEquals(0, scrollDelta(itemOffset = 64))
    }

    @Test
    fun `reveals only the category when both its heading and row are clipped`() {
        assertEquals(-5, scrollDelta(itemOffset = -33, headingSize = 28))
    }

    private fun scrollDelta(itemOffset: Int, headingSize: Int = 0): Int =
        catalogCategoryScrollDelta(
            itemOffset = itemOffset,
            itemSize = 36 + headingSize,
            leadingContentSize = headingSize,
            viewportStart = 0,
            viewportEnd = 100,
        )
}
