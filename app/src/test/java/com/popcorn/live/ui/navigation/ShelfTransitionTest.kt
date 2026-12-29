package com.popcorn.live.ui.navigation

import com.popcorn.live.ui.theme.PopcornMotion
import androidx.compose.ui.geometry.Rect
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.home.HomeShelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShelfTransitionTest {
    @Test
    fun windowCoordinatesKeepTheFirstTwoColumnsInsideTheSourceOnHdAndFullHd() {
        for (factor in listOf(1f, 1.5f, 3f)) {
            val width = 1280f * factor
            val rect = Rect(930f * factor, 311f * factor, 1186f * factor, 456f * factor)
            val (x, y, scale) = shelfTransform(rect, width, width * 9f / 16f)
            assertEquals(rect.left + rect.width * .07f, x + width * .0435f * scale, .01f)
            assertEquals(rect.top + rect.height * .14f, y + width * (.159f + .336f * .02f) * scale, .01f)
            assertEquals(rect.width * .41f, width * .913f * .5f * scale, .01f)
        }
    }

    @Test
    fun onlyFullyCoveredPixelsAreSkippedDuringTheFlash() {
        val transform = ShelfTransform(800f, 160f, .25f)
        assertEquals(Rect(401f, 81f, 1199f, 529f), transform.opaqueArea(.4825f, 1280f, 720f))
        assertEquals(Rect(1f, 1f, 1919f, 1079f), transform.opaqueArea(1f, 1920f, 1080f))
        assertEquals(Rect(0f, 0f, 679f, 381.5f), ShelfTransform(-80f, -45f, .125f).opaqueArea(.4825f, 1280f, 720f))
    }

    @Test
    fun missingOrOffscreenCardsUseTheSameFallback() {
        val expected = shelfTransform(null, 1280f, 720f)
        assertEquals(expected, shelfTransform(Rect.Zero, 1280f, 720f))
        assertEquals(expected, shelfTransform(Rect(-100f, 0f, -5f, 10f), 1280f, 720f))
        assertEquals(PopcornMotion.MOVIE_OPEN_MILLIS, SHELF_OPEN_MILLIS)
        assertEquals(PopcornMotion.CONTROLS_MILLIS, SHELF_CLOSE_MILLIS)
    }

    @Test
    fun crossCatalogIdsAndThePagedFallbackAreDistinct() {
        assertEquals(setOf(MediaKind.Movies to 7, MediaKind.Series to 7),
            mediaKeys(setOf("7", "unknown"), setOf("7")))
        assertNull(HomeShelf("Films", emptyList()).mediaKeys())
    }
}
