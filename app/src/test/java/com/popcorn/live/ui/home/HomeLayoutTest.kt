package com.popcorn.live.ui.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    @Test
    fun safeAreasAndFourCardsRemainAlignedAtEachTvDensity() {
        for ((width, height, scale) in listOf(
            Triple(960, 540, 1f), Triple(1280, 720, 1f),
            Triple(1280, 720, 4f / 3), Triple(1920, 1080, 1.5f), Triple(1920, 1080, 2f),
        )) {
            val density = scale * .85f
            val w = (width / density).dp
            val h = (height / density).dp
            for (fontScale in listOf(1f, 1.15f, 1.3f)) {
                val minimum = (34 * fontScale).dp + HomeGap + 2.dp
                val layout = HomeLayout(w, h, minimum)
                assertTrue(layout.headerTop >= h * .03f)
                assertTrue(layout.headerTop + layout.headerHeight < layout.deckTop)
                assertTrue(layout.headingHeight >= minimum)
                assertTrue(layout.deckTop + layout.deckHeight <= layout.peekTop)
                assertTrue(layout.peekTop + layout.peekHeight + layout.footerInset + (17 * fontScale).dp <= h)
                assertTrue(layout.shelfTop + layout.rowStep * 2 <= layout.peekTop + layout.peekHeight)
                assertTrue(layout.stripTop + layout.cardHeight < layout.rowStep)
                val right = layout.inset + layout.cardWidth * 4 + layout.cardGap * 3
                assertTrue(right <= w - layout.inset)
                assertTrue(right + layout.cardWidth + layout.cardGap > w)
                val hole = homePreviewBounds(width, height, minimum.value * density)
                assertEquals((layout.deckTop + layout.headingHeight).value * density, hole.top, 1f)
                val bottom = layout.deckTop + layout.deckHeight - layout.programmeHeight - layout.stationsHeight
                assertEquals(bottom.value * density, hole.bottom, 1f)
                assertTrue(hole.height > 0 && hole.width > 0)
            }
        }
    }
}
