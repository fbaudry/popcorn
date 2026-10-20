package com.popcorn.live.ui.media

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTitlePresentationTest {
    @Test
    fun separatesKnownUppercaseSuffixesInTheirOriginalOrder() {
        assertEquals(
            MediaTitlePresentation("Un voyage", listOf("MULTI", "FHD")),
            mediaTitlePresentation("Un voyage (2014) MULTI FHD", "2014-01-01"),
        )
        assertEquals(
            MediaTitlePresentation("Un voyage", listOf("UHD", "HEVC", "VOSTFR")),
            mediaTitlePresentation("Un voyage | UHD / HEVC - VOSTFR", null),
        )
        assertEquals(
            MediaTitlePresentation("Un voyage", listOf("FR", "VF", "4K")),
            mediaTitlePresentation("[FR] Un voyage [VF] (4K)", null),
        )
    }

    @Test
    fun removesMatchingYearOnlyWhenItIsDisplayedSeparately() {
        assertEquals(MediaTitlePresentation("Un voyage"), mediaTitlePresentation("Un voyage (2014)", "2014-02-01"))
        assertEquals(MediaTitlePresentation("Un voyage (2014)"), mediaTitlePresentation("Un voyage (2014)", null))
        assertEquals(MediaTitlePresentation("Un voyage (2014)"), mediaTitlePresentation("Un voyage (2014)", "2024"))
        assertEquals(MediaTitlePresentation("Un voyage"), mediaTitlePresentation("Un voyage 2014", "2014"))
        assertEquals(MediaTitlePresentation("Un voyage2014"), mediaTitlePresentation("Un voyage2014", "2014"))
        assertEquals(MediaTitlePresentation("Un voyage-2014"), mediaTitlePresentation("Un voyage-2014", "2014"))
        assertEquals(MediaTitlePresentation("Un voyage"), mediaTitlePresentation("Un voyage - 2014", "2014"))
        assertEquals(
            MediaTitlePresentation("Un voyage", listOf("HD", "VF")),
            mediaTitlePresentation("Un voyage HD (2014) VF", "2014"),
        )
    }

    @Test
    fun preservesMeaningfulNumbersDifferentYearsAndUnknownDates() {
        assertEquals(MediaTitlePresentation("Le voyage2049"), mediaTitlePresentation("Le voyage2049", "2017"))
        assertEquals(MediaTitlePresentation("Une héroïne1984"), mediaTitlePresentation("Une héroïne1984", "2020"))
        assertEquals(MediaTitlePresentation("Un voyage2018"), mediaTitlePresentation("Un voyage2018", null))
        assertEquals(MediaTitlePresentation("Un voyage12014"), mediaTitlePresentation("Un voyage12014", "2014"))
        listOf("2014", "20142014", "2001 2014").forEach { title ->
            assertEquals(title, MediaTitlePresentation(title), mediaTitlePresentation(title, "2014"))
        }
        assertEquals(
            MediaTitlePresentation("Un voyage2014"),
            mediaTitlePresentation("Un voyage2014 2014", "2014"),
        )
        assertEquals(
            MediaTitlePresentation("Un voyage", listOf("DE", "FHD")),
            mediaTitlePresentation("DE|Un voyage 2018 FHD", "2018"),
        )
    }

    @Test
    fun keepsUnknownLowercaseAndEmbeddedTokensInTheTitle() {
        listOf("Un voyage Fhd", "Un voyage hd", "Un voyage 4k", "Un voyageFHD", "Un voyage-FHD", "Un voyage HD REMASTERED", "Un voyage [HDR]").forEach { title ->
            assertEquals(title, MediaTitlePresentation(title), mediaTitlePresentation(title, null))
        }
        assertEquals(
            MediaTitlePresentation("Un voyage REMASTERED", listOf("FHD")),
            mediaTitlePresentation("Un voyage REMASTERED FHD", null),
        )
    }

    @Test
    fun neverConsumesAnEntireTitleOrTokenOnlyTitle() {
        listOf("HD", "4K", "VF", "MULTI", "HD FHD", "(2014)", "2014").forEach { title ->
            assertEquals(title, MediaTitlePresentation(title), mediaTitlePresentation(title, "2014"))
        }
        assertEquals(MediaTitlePresentation("HD"), mediaTitlePresentation("HD (2014)", "2014"))
    }

    @Test
    fun preservesYearsAndQualitiesInGeneralCatalogDisplayIncludingLiveNames() {
        assertEquals("Canal du voyage FHD", com.popcorn.live.ui.navigation.catalogDisplayTitle("|FR| Canal du voyage FHD"))
        assertEquals("Un voyage (2014)", mediaTitlePresentation("Un voyage (2014) FHD FHD", null).title)
        assertEquals(listOf("FHD"), mediaTitlePresentation("Un voyage (2014) FHD FHD", null).versionLabels)
    }

    @Test
    fun keepsPrefixLanguagesVisibleBesideSuffixVersions() {
        assertEquals(
            MediaTitlePresentation("Un voyage", listOf("DE")),
            mediaTitlePresentation("DE|Un voyage", null),
        )
        assertEquals(
            MediaTitlePresentation("Un voyage", listOf("FR", "VF", "FHD")),
            mediaTitlePresentation("|FR| [VF] Un voyage VF FHD", null),
        )
        assertEquals(
            MediaTitlePresentation("HD FHD", listOf("DE")),
            mediaTitlePresentation("[DE] HD FHD", null),
        )
        assertEquals(
            MediaTitlePresentation("|UNKNOWN| Un voyage", listOf("FHD")),
            mediaTitlePresentation("|UNKNOWN| Un voyage FHD", null),
        )
    }
}
