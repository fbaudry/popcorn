package com.popcorn.live.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogLabelsTest {
    @Test
    fun removesOnlyRecognizedDelimitedLanguagePrefixes() {
        assertEquals("Une aventure (2025)", catalogDisplayTitle(" |FR| [VF] Une aventure (2025) "))
        assertEquals("Une aventure", catalogDisplayTitle("EN - Une aventure"))
        assertEquals("Une aventure", catalogDisplayTitle("VOSTFR: Une aventure"))
        assertEquals("|ACME| Une aventure", catalogDisplayTitle("|ACME| Une aventure"))
        assertEquals("[REC]", catalogDisplayTitle("[REC]"))
        assertEquals("FR 24", catalogDisplayTitle("FR 24"))
        assertEquals("|FR|", catalogDisplayTitle("|FR|"))
    }

    @Test
    fun categoryLabelsKeepLanguageAsQualifierAndPreserveQualityAndBrands() {
        assertEquals(CatalogMenuLabel("Drama · Romance", "FR"), catalogMenuLabel("|FR| DRAMA | ROMANCE"))
        assertEquals(CatalogMenuLabel("Netflix 4K", "FR"), catalogMenuLabel("|FR| NETFLIX 4K"))
        assertEquals(CatalogMenuLabel("HBO · TV HD", "EN"), catalogMenuLabel("[EN] HBO | TV HD"))
        assertEquals(CatalogMenuLabel("Canal+ · Disney+", "FR"), catalogMenuLabel("|FR| CANAL+ | DISNEY+"))
        assertEquals("Netflix 4K · FR", catalogMenuLabel("|FR| NETFLIX 4K").scopeTitle)
    }

    @Test
    fun preservesMixedCaseAccentsAndMeaningfulYear() {
        assertEquals("Étrange été (2025)", catalogDisplayTitle("[FR] Étrange   été (2025)"))
        assertEquals("Jeunesse · Découvertes", catalogMenuLabel("Jeunesse | Découvertes").title)
        assertNull(catalogMenuLabel("Jeunesse").qualifier)
        assertEquals(CatalogMenuLabel("Cinéma", "FR · VF"), catalogMenuLabel("|FR| [VF] CINÉMA"))
    }

    @Test
    fun exposesOnlyRecognizedLanguagePrefixesAsDistinctLabels() {
        assertEquals(listOf("DE"), catalogLanguageLabels("DE|Un voyage"))
        assertEquals(listOf("FR", "VF"), catalogLanguageLabels("|fr| [VF] |FR| Un voyage"))
        assertEquals(emptyList<String>(), catalogLanguageLabels("|UNKNOWN| Un voyage"))
        assertEquals(emptyList<String>(), catalogLanguageLabels("[REC]"))
        assertEquals(emptyList<String>(), catalogLanguageLabels("DE"))
        assertEquals(emptyList<String>(), catalogLanguageLabels("|FR|"))
    }

    @Test
    fun preservesProviderBrandAndVideoAcronymsInCategories() {
        assertEquals("HEVC · HDR SDR · AV1 TS", catalogMenuLabel("HEVC | HDR SDR | AV1 TS").title)
        assertEquals("DAZN · TV+ · VOST VOSTFR", catalogMenuLabel("DAZN | TV+ | VOST VOSTFR").title)
    }

    @Test
    fun metadataOmitsZeroMissingAndInvalidScoresAndFormatsFrenchDecimal() {
        assertEquals("2025 · ★ 8,4", catalogMetadataLabel("2025-10-01", "8.4"))
        assertEquals("2025 · ★ 8,4", catalogMetadataLabel("2025", "8,4"))
        assertEquals("2025", catalogMetadataLabel("2025-10-01", "0"))
        assertEquals("", catalogMetadataLabel(null, "n/a"))
        assertEquals("", catalogMetadataLabel(null, "11"))
        assertEquals("", catalogMetadataLabel(null, "NaN"))
        assertEquals("★ 10,0", catalogMetadataLabel(null, "10"))
    }
}
