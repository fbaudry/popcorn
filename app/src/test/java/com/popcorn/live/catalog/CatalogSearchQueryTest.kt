package com.popcorn.live.catalog

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSearchQueryTest {
    @Test
    fun matchesIgnoreCaseAccentsPunctuationAndWordOrder() {
        val query = CatalogSearchQuery("  NOUVELLE etoiles  ")

        assertTrue(query.matches("Étoiles : l’aube nouvelle (2026)"))
        assertFalse(query.matches("Étoiles : un autre voyage"))
    }

    @Test
    fun punctuationSeparatesSearchTerms() {
        assertTrue(CatalogSearchQuery("aube-nouvelle").matches("L’aube : nouvelle"))
        assertTrue(CatalogSearchQuery("l'aube").matches("L’aube nouvelle"))
    }

    @Test
    fun blankQueriesMatchTheWholeCatalog() {
        assertTrue(CatalogSearchQuery(" \t ").matches("Un titre"))
        assertTrue(CatalogSearchQuery("… - :").matches("Un titre"))
    }

    @Test
    fun matchingDoesNotRequireLatinTitles() {
        assertTrue(CatalogSearchQuery("東京").matches("東京の物語"))
        assertFalse(CatalogSearchQuery("大阪").matches("東京の物語"))
    }

    @Test
    fun oneEditAllowsFourTypoKindsAndRejectsTwoEditsOrNoEdit() {
        assertTrue(CatalogSearchQuery.differsByOneEdit("voyge", "voyage"))
        assertTrue(CatalogSearchQuery.differsByOneEdit("voyyage", "voyage"))
        assertTrue(CatalogSearchQuery.differsByOneEdit("voyxge", "voyage"))
        assertTrue(CatalogSearchQuery.differsByOneEdit("voyaeg", "voyage"))
        assertFalse(CatalogSearchQuery.differsByOneEdit("vxypge", "voyage"))
        assertFalse(CatalogSearchQuery.differsByOneEdit("voyage", "voyage"))
        assertFalse(CatalogSearchQuery.differsByOneEdit("voy", "voyage"))
    }

    @Test
    fun shortNumericAndMixedTermsRemainStrict() {
        assertFalse(CatalogSearchQuery.canApproximate("nord"))
        assertFalse(CatalogSearchQuery.canApproximate("20266"))
        assertFalse(CatalogSearchQuery.canApproximate("s01e02"))
        assertTrue(CatalogSearchQuery.canApproximate("voyage"))
        assertFalse(CatalogSearchQuery("voyge").matches("Voyage"))
    }
}
