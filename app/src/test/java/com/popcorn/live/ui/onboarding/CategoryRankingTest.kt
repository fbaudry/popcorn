package com.popcorn.live.ui.onboarding

import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MediaKind.Movies
import com.popcorn.live.catalog.MediaKind.Series
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryRankingTest {
    @Test
    fun namesKeepSourceOrderOpaqueKeysAndEveryHomonymWithoutLeakingIdentifiers() {
        val longName = "Films de Noël et comédies inattendues à partager en famille"
        val source = listOf(
            category("Ω/a", "|FR| FILMS | COMÉDIES"),
            category("007", "[EN] Comédies"),
            category("7", "FR: Comédies"),
            category("Ω/a", "Comédies", Series),
            category("H", "Comédies · FR · 2"),
            category("x", "  "),
            category("y", "01"),
            category("z", longName),
        )
        val choices = categoryChoices(source)

        assertEquals(source, choices.map { it.category })
        assertEquals(
            listOf("Comédies · FR", "Comédies · EN", "Comédies · FR · 3", "Comédies",
                "Comédies · FR · 2", "Sans nom", "01", longName),
            choices.map { it.label },
        )
        assertEquals(choices, categoryChoices(source))
    }

    @Test
    fun shortlistBalancesFormatsReservesUnlabeledTopicsAndFindsLatePreferences() {
        val source = (1..200).map { category("m$it", "Action") } +
            (1..100).map { category("n$it", "$it") } +
            (1..130).map { category("s$it", "Drame", Series) } +
            listOf(category("Ω", "[FR] Science-fiction"), category("Ω", "Séries SF", Series))
        val choices = categoryChoices(source)
        val viewer = Premiere(genres = mapOf("Science-fiction" to 2))
        val selected = categoryCandidates(choices, viewer)

        assertEquals(64, selected.size)
        assertEquals(32, selected.count { it.category.kind == Series })
        assertTrue(selected.containsAll(choices.takeLast(2)))
        assertTrue(selected.any { it.label == "100" })
        assertEquals(selected, categoryCandidates(choices, viewer))
        assertEquals(emptyList<CategoryChoice>(), categoryCandidates(choices, null, limit = 0))
        assertEquals(choices.takeLast(2), categoryCandidates(choices.takeLast(2), null))
        assertEquals(7, categoryCandidates(choices.take(300), null, 7).size)
        assertEquals(7, categoryCandidates(choices.take(300) + choices.last(), viewer, 7).size)
        assertEquals(1, categoryCandidates(choices, viewer, 1).size)
    }

    @Test
    fun labelsAndSamplesMayIndependentlyRevealATopicButNeverInventOne() {
        val sources = listOf(
            category("A", "Horreur"),
            category("B", "01"),
            category("C", "02"),
            category("D", "03"),
            category("E", "|FR| Documentaires"),
            category("F", "Séries SF", Series),
            category("G", "Comédies"),
        )
        val choices = categoryChoices(sources)
        val samples = listOf(
            sources[0].item(1, genre = "Action"),
            sources[1].item(2, genre = "Ciencia ficción"),
            sources[2].item(3),
            sources[3].item(4, genre = "Horror"),
            sources[4].item(5, genre = "Inconnu"),
            sources[5].item(6),
        )
        val viewer = Premiere(
            genres = mapOf("Science-fiction" to 2, "Horreur" to -1),
            interests = listOf("Séries"),
        )

        val ranked = rankedCategories(choices, viewer, samples.byCategory())

        assertEquals(listOf("F", "B", "A"), ranked.map { it.category.id })
        assertEquals("01", ranked[1].label)
        assertTrue(rankedCategories(choices, viewer, emptyMap()).isEmpty())
        assertEquals(sources, choices.map { it.category })
    }

    @Test
    fun titleLanguageOverridesTheShelfEvenAcrossEnglishAndFrenchProfiles() {
        val french = category("en", "|EN| Action")
        val english = category("fr", "|FR| Action")
        val choices = categoryChoices(listOf(french, english))
        val samples = listOf(french.item(1, "[VFQ] Un"), english.item(2, "[ENG] Two")).byCategory()

        assertEquals(french, rankedCategories(choices, null, samples).first().category)
        val viewer = Premiere(prefs = listOf(0, 1))
        assertEquals(english, rankedCategories(choices, viewer, samples).first().category)
        val withoutTitles = listOf(french.item(3), english.item(4)).byCategory()
        assertEquals(french, rankedCategories(choices, viewer, withoutTitles).first().category)
    }

    @Test
    fun subtitleMultiCountryAndLanguagesOutsideTheSettingsDoNotClaimFrenchAudio() {
        val source = (1..6).map { category("$it", "|FR| Drame") }
        val editions = listOf("[MULTI] A", "[PL] B", "[CA] C", "[VOSTFR] D", "[VF] E", "[US] F")
        val items = source.mapIndexed { index, category -> category.item(index + 1, editions[index]) }
        val choices = categoryChoices(source)

        val ranked = rankedCategories(choices, Premiere(), items.byCategory())
        assertEquals(listOf("5", "4", "1", "2", "3", "6"), ranked.map { it.category.id })
        val english = Premiere(prefs = listOf(0, 1, 4))
        assertEquals("1", rankedCategories(choices, english, items.byCategory()).first().category.id)
    }

    @Test
    fun alternatesFormatsAndVariesTopicsBeforeOfferingTheRemainingChoices() {
        val source = listOf(
            category("1", "Action"), category("2", "Action"), category("3", "Comédies"),
            category("1", "Action", Series), category("2", "Documentaires", Series),
        )
        val choices = categoryChoices(source)
        val viewer = Premiere(genres = mapOf("Action" to 2), pace = "Un film")
        val samples = source.mapIndexed { index, category -> category.item(index + 1) }.byCategory()
        val ranked = rankedCategories(choices, viewer, samples)

        assertEquals(listOf(source[0], source[4], source[2]), ranked.take(3).map { it.category })
        assertEquals(choices.toSet(), ranked.toSet())
    }

    @Test
    fun averagesTheSampleAndDoesNotPromoteANegativeMatchForVariety() {
        val mixed = category("1", "|FR| Action")
        val preferred = category("2", "02")
        val weak = category("3", "Comédie")
        val other = category("4", "03")
        val choices = categoryChoices(listOf(mixed, preferred, weak, other))
        val samples = listOf(
            mixed.item(1), mixed.item(2), mixed.item(3, "[EN] Three"),
            preferred.item(4, "[VF] Quatre", "Action"),
            weak.item(5, "[EN] Five"), other.item(6, genre = "Action"),
        ).byCategory()

        val ranked = rankedCategories(choices, Premiere(), samples)

        assertEquals(listOf(preferred, mixed, other, weak), ranked.map { it.category })
    }

    @Test
    fun filtersOnlyIneligibleTitlesAndRecalculatesTheSampleDenominator() {
        val category = category("same", "Comédie")
        val choice = categoryChoices(listOf(category)).single()
        val items = (1..8).map { category.item(it) }
        val viewer = Premiere(genres = mapOf("Horreur" to -1))
        val blocked = items.dropLast(1) + items.last().copy(genre = "Comedy, horror")
        val scorer = PremiereCategoryScorer(viewer)

        assertEquals(items, scorer.preview(category, items))
        assertTrue(scorer.preview(category, emptyList()).isEmpty())
        assertEquals(items.dropLast(1), scorer.preview(category, blocked))
        assertEquals(blocked, PremiereCategoryScorer(null).preview(category, blocked))
        assertEquals(listOf(choice), rankedCategories(listOf(choice), viewer, blocked.byCategory()))
        for (rating in listOf("no", "seen")) {
            val rated = viewer.copy(ratings = mapOf(items.last().premiereId() to rating))
            val filtered = PremiereCategoryScorer(rated)
            assertEquals(items.dropLast(1), filtered.preview(category, items))
            assertEquals(listOf(choice), rankedCategories(listOf(choice), rated, items.byCategory()))
            assertTrue(rankedCategories(listOf(choice), rated, items.takeLast(1).byCategory()).isEmpty())
            val mixed = listOf(items.first().copy(name = "[FR] Une idée"), items.last())
            assertTrue(filtered.sample(category, mixed)!!.preferredLanguage)
        }
        assertTrue(scorer.preview(category, listOf(items.first().copy(kind = Series))).isEmpty())
        assertTrue(scorer.preview(category, listOf(items.first().copy(categoryId = "other"))).isEmpty())
        assertEquals((1..8).toList(), items.map { it.id })
    }

    private fun category(id: String, name: String, kind: MediaKind = Movies) = MediaCategory(id, name, kind, 0)

    private fun MediaCategory.item(itemId: Int, title: String = "Titre $itemId", genre: String? = null) =
        MediaItem(itemId, kind, title, id, null, null, genre, null, null, null, itemId)

    private fun List<MediaItem>.byCategory() = groupBy { it.kind to it.categoryId }
}
