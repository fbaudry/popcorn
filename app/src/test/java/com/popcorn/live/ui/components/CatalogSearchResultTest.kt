package com.popcorn.live.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogSearchResultTest {
    @Test
    fun homonymsKeepTheirOwnEditionAndResume() {
        val france = CatalogSearchResult(
            key = "40",
            title = "La traversée",
            versionLabels = listOf("FR", "VFF"),
            resumePositionMillis = 2_520_000L,
        )
        val quebec = CatalogSearchResult(
            key = "41",
            title = "La traversée",
            versionLabels = listOf("FR", "VFQ"),
        )

        assertEquals("Français (France) · VFF · 42 min", france.movieVersionLine("Drame"))
        assertEquals("Français (Québec) · VFQ", quebec.movieVersionLine("Drame"))
    }

    @Test
    fun catalogueTagsDoNotImplyRegionalAudioOrAnUnstartedResume() {
        val multi = CatalogSearchResult(
            key = "56",
            title = "Traversée",
            versionLabels = listOf("FR", "4K", "MULTI"),
            resumePositionMillis = 0L,
        )
        val unknown = CatalogSearchResult(key = "57", title = "Traversée")

        assertEquals("FR · 4K · MULTI", multi.movieVersionLine(null))
        assertEquals("Version non précisée · Aventure", unknown.movieVersionLine("Aventure"))
    }
}
