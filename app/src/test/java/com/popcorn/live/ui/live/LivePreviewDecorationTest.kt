package com.popcorn.live.ui.live

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePreviewDecorationTest {
    private val viewport = Rect(0f, 0f, 1920f, 1080f)

    @Test
    fun homeBackdropHasSquareCornersAndNoBorderBeforeAndAfterPromotion() {
        for (fullscreen in listOf(false, true)) {
            val decoration = LivePreviewDecoration(viewport, viewport, fullscreen)
            assertEquals(0.dp, decoration.cornerRadius(viewport))
            assertFalse(decoration.showBorder)
        }
    }

    @Test
    fun liveTileLosesItsBorderImmediatelyAndItsCornersGradually() {
        val preview = Rect(1280f, 0f, 1920f, 360f)
        val browsing = LivePreviewDecoration(preview, viewport, fullscreen = false)
        assertTrue(browsing.showBorder)
        assertEquals(32.dp, browsing.cornerRadius(preview))

        val opening = LivePreviewDecoration(preview, viewport, fullscreen = true)
        assertFalse(opening.showBorder)
        assertEquals(32.dp, opening.cornerRadius(preview))
        assertEquals(16.dp, opening.cornerRadius(Rect(640f, 0f, 1920f, 720f)))
        assertEquals(0.dp, opening.cornerRadius(viewport))
    }
}
