package com.popcorn.live.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Test

class PopcornDesignTest {
    @Test
    fun silverIsSharedByActionsAndFocusAndRedIsReservedForLive() {
        assertEquals(
            listOf(0xFF0D0E11, 0xFF15181D, 0xFF1C2025, 0xFF272D34, 0xFF333A42,
                0xFFF3F4F2, 0xFFAEB8C2, 0xFFD3DCE4, 0xFFDC5364).map { Color(it) },
            listOf(Obsidian, SurfaceLow, SurfaceHigh, SurfaceHighest, OutlineGhost,
                TextPrimary, TextSecondary, Accent, LiveRed),
        )
        assertEquals(Accent, CinemaFocus)
        assertEquals(Accent, FocusSurface)
        assertEquals(Obsidian, FocusText)
    }

    @Test
    fun theTvLayoutIsScaledExactlyOnceWithoutReducingSystemTypePreferences() {
        for (dpi in listOf(160, 213, 320)) {
            for (scale in listOf(.85f, 1f, 1.3f)) {
                val density = popcornDensity(Density(dpi / 160f, scale))
                assertEquals(dpi / 160f * .85f, density.density, .0001f)
                assertEquals(scale, density.fontScale, .0001f)
            }
        }
    }

    @Test
    fun douxConstrainsArtworkAndPanelDurations() {
        assertEquals(1.02f, PopcornMotion.ARTWORK_FOCUS_SCALE)
        assertEquals(120, PopcornMotion.FOCUS_MILLIS)
        assertEquals(115, PopcornMotion.CONTEXT_MILLIS)
        assertEquals(155, PopcornMotion.CONTROLS_MILLIS)
    }
}
