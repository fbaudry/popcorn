package com.popcorn.live.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchableCatalogTest {
    @Test
    fun repeatedSearchesUseThePreparedTitlesAndKeepCatalogOrder() {
        var titleReads = 0
        val catalog = SearchableCatalog(
            listOf("Étoiles : aube nouvelle", "Une autre histoire", "Étoiles - nouvelle saison"),
        ) { title ->
            titleReads += 1
            title
        }

        assertEquals(
            listOf("Étoiles : aube nouvelle", "Étoiles - nouvelle saison"),
            catalog.matching(CatalogSearchQuery("NOUVELLE etoiles")),
        )
        assertEquals(listOf("Une autre histoire"), catalog.matching(CatalogSearchQuery("autre")))
        assertEquals(3, titleReads)
    }

    @Test
    fun changingTheSourceListDoesNotInvalidateThePreparedTitles() {
        val items = mutableListOf("Été", "Hiver")
        val catalog = SearchableCatalog(items) { it }
        items.clear()

        assertEquals(listOf("Été"), catalog.matching(CatalogSearchQuery("ete")))
        assertEquals(listOf("Été", "Hiver"), catalog.matching(CatalogSearchQuery("")))
        assertEquals(emptyList<String>(), catalog.matching(CatalogSearchQuery("printemps")))
    }

    @Test
    fun exactResultsKeepTheirOrderAndSuppressApproximateAlternatives() {
        val catalog = SearchableCatalog(listOf("Voyage nord", "Voyages sud", "Voyage nuit", "Voyaxe matin")) { it }

        val result = catalog.search(CatalogSearchQuery("voyage"))

        assertEquals(listOf("Voyage nord", "Voyages sud", "Voyage nuit"), result.items)
        assertFalse(result.isApproximate)
    }

    @Test
    fun exactResultsOutsideScopeDoNotHideApproximateResultsInsideIt() {
        val catalog = SearchableCatalog(listOf("Voyage nord", "Voyaxe matin", "Voyaxe soir")) { it }

        val result = catalog.search(CatalogSearchQuery("voyage")) { it.endsWith("matin") }

        assertEquals(listOf("Voyaxe matin"), result.items)
        assertTrue(result.isApproximate)
    }

    @Test
    fun oneTypoFindsAccentedTitlesInCatalogOrderWhileOtherTermsStayStrict() {
        val catalog = SearchableCatalog(
            listOf("Étoiles : grand voyage", "Étoiles : autre voyage", "Grand voyage vers les étoiles"),
        ) { it }

        val result = catalog.search(CatalogSearchQuery("grand ETOLIES"))

        assertEquals(listOf("Étoiles : grand voyage", "Grand voyage vers les étoiles"), result.items)
        assertTrue(result.isApproximate)
        assertEquals(result.items, catalog.matching(CatalogSearchQuery("grand ETOLIES")))
        assertEquals(emptyList<String>(), catalog.search(CatalogSearchQuery("grnad etolies")).items)
    }

    @Test
    fun editsAtEveryWordPositionAreFoundWithoutLosingPrefixEdits() {
        val word = "orchidee"
        val catalog = SearchableCatalog(listOf(word)) { it }
        val variants = buildSet {
            for (index in word.indices) {
                add(word.removeRange(index, index + 1))
                add(word.replaceRange(index, index + 1, "x"))
                if (index < word.lastIndex && word[index] != word[index + 1]) {
                    add(word.replaceRange(index, index + 2, "${word[index + 1]}${word[index]}"))
                }
            }
            for (index in 0..word.length) add(word.substring(0, index) + "x" + word.substring(index))
        }

        for (variant in variants) {
            val query = CatalogSearchQuery(variant)
            val result = catalog.search(query)
            assertEquals("Query: $variant", listOf(word), result.items)
            assertEquals("Query: $variant", !query.matches(word), result.isApproximate)
        }
    }

    @Test
    fun numbersShortWordsAndLanguageTagsCannotBeCorrected() {
        val catalog = SearchableCatalog(listOf("FR Nord Voyage 2026", "VO Voyage s01e02")) { it }

        for (query in listOf("fx voyage", "nrod voyage", "voyage 2025", "voyage s01e03", "20266")) {
            val result = catalog.search(CatalogSearchQuery(query))
            assertEquals("Query: $query", emptyList<String>(), result.items)
            assertFalse(result.isApproximate)
        }
        assertEquals(listOf("FR Nord Voyage 2026"), catalog.search(CatalogSearchQuery("fr voyge 2026")).items)
    }

    @Test
    fun twoEditsInOneWordAndUnrelatedTitlesDoNotProduceSuggestions() {
        val catalog = SearchableCatalog(listOf("Voyage", "Archipel")) { it }

        assertEquals(emptyList<String>(), catalog.search(CatalogSearchQuery("vxypge")).items)
        assertEquals(emptyList<String>(), catalog.search(CatalogSearchQuery("montagne")).items)
        assertFalse(catalog.search(CatalogSearchQuery("montagne")).isApproximate)
        assertFalse(catalog.search(CatalogSearchQuery(" ")).isApproximate)
    }

    @Test
    fun fiftyThousandTitlesAreReadOnceAndReusedForExactAndApproximateSearches() {
        var titleReads = 0
        val items = List(50_000) { index -> "Chroniques - volume $index" } + "Étoiles du soir"
        val catalog = SearchableCatalog(items) {
            titleReads++
            it
        }

        assertFalse(catalog.isApproximateSearchPrepared)
        assertEquals(items, catalog.search(CatalogSearchQuery("")).items)
        assertFalse(catalog.isApproximateSearchPrepared)
        assertEquals(0, titleReads)
        assertEquals(emptyList<String>(), catalog.search(CatalogSearchQuery("99999999")).items)
        assertEquals(emptyList<String>(), catalog.search(CatalogSearchQuery("zzzz")).items)
        assertFalse(catalog.isApproximateSearchPrepared)

        val initialExact = catalog.search(CatalogSearchQuery("chroniques volume 49999"))
        assertEquals(listOf("Chroniques - volume 49999"), initialExact.items)
        assertFalse(catalog.isApproximateSearchPrepared)

        repeat(3) {
            val exact = catalog.search(CatalogSearchQuery("chroniques volume 49999"))
            assertEquals(listOf("Chroniques - volume 49999"), exact.items)
            assertFalse(exact.isApproximate)
            val approximate = catalog.search(CatalogSearchQuery("etolies soir"))
            assertEquals(listOf("Étoiles du soir"), approximate.items)
            assertTrue(approximate.isApproximate)
            assertTrue(catalog.isApproximateSearchPrepared)
        }
        assertEquals(items.size, titleReads)
    }
}
