package com.popcorn.live.ui.home

import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.MediaKind.Movies
import com.popcorn.live.catalog.MediaKind.Series
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.ui.onboarding.Premiere
import com.popcorn.live.ui.onboarding.categoryChoices
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryShelvesTest {
    private val source = listOf(
        MediaCategory("0/α", "03", Movies, 0), MediaCategory("0/α", "03", Series, 0),
        MediaCategory("01", "Comédies", Movies, 1), MediaCategory("02", "Comédies", Movies, 2),
    )
    private val choices = categoryChoices(source)

    private fun items(kind: MediaKind, key: String) = (100 downTo 93).map {
        MediaItem(it, kind, "Titre $it", key, null, null, "Comédie", null, null, null, 100 - it)
    }

    @Test
    fun samplesOncePerKindAndOpensTheWholeSourceInItsOwnOrder() = runTest {
        val batches = mutableListOf<MediaKind>()
        val rows = categoryShelves(choices, Premiere(), { kind, ids ->
            batches += kind
            ids.associateWith { items(kind, it).take(3) }
        }, ::items)
        assertEquals(listOf(Movies, Series), batches)
        assertEquals(4, rows.size)
        assertEquals(setOf(AppSection.Movies, AppSection.Series), rows.take(2).map { it.section }.toSet())
        rows.forEach { row ->
            assertTrue(row.collection.isEmpty())
            assertEquals(9, row.cards.size)
            assertEquals(HomeCard.More(row.section), row.cards.last())
            val titles = row.cards.filterIsInstance<HomeCard.Title>().map { it.item }
            assertEquals(items(titles.first().kind, CatalogMenuIds.categoryId(row.menu)!!), titles)
        }
    }

    @Test
    fun visitStaysStillAcrossRefreshAndOnlyOneRowRotatesOnReentry() {
        val visits = CategoryVisits()
        val rows = choices.map { it.shelf(items(it.category.kind, it.category.id)) }
        visits.enter(rows)
        assertEquals(rows.take(3), visits.rows(rows.reversed()))
        visits.leave()
        assertEquals(rows.take(2) + rows[3], visits.rows(rows))
        val renamed = categoryChoices(listOf(source[0].copy(name = "Autre nom"))).single().shelf()
        assertEquals(renamed.id, rows[0].id)
        assertNotEquals(rows[1].id, rows[0].id)
        val directory = CategoryDirectory(choices)
        assertEquals("03", directory.names[Series to "0/α"])
        assertEquals(source[0], directory.find(Movies, "0/α")?.category)
    }

    @Test
    fun refusalAtPositionEightDoesNotTruncateCatalogOrRemoveDirectoryEntry() = runTest {
        val viewer = Premiere(ratings = mapOf("Movies:93" to "no"))
        val rows = categoryShelves(choices, viewer, { kind, ids ->
            ids.associateWith { items(kind, it).take(3) }
        }, ::items)
        assertEquals(4, rows.size)
        for (row in rows) {
            val expected = if (row.section == AppSection.Movies) 100 downTo 94 else 100 downTo 93
            assertEquals(expected.toList(), row.cards.filterIsInstance<HomeCard.Title>().map { it.item.id })
            assertEquals(HomeCard.More(row.section), row.cards.last())
            assertTrue(row.collection.isEmpty())
        }
        assertEquals(4, CategoryDirectory(choices).names.size)
    }

    @Test
    fun completeRowsPrecedeSingletonsAndExplicitLanguageBeatsAnUnrelatedLabel() = runTest {
        val categories = categoryChoices(listOf(
            MediaCategory("a", "Comédies", Movies, 0), MediaCategory("b", "Drame", Movies, 1),
            MediaCategory("c", "[EN] Aventure", Movies, 2),
        ))
        fun titles(kind: MediaKind, id: String) = when (id) {
            "a" -> items(kind, id).take(1)
            "b" -> items(kind, id)
            else -> items(kind, id).map { it.copy(name = "[VF] " + it.name, genre = "Action") }
        }
        val viewer = Premiere(genres = mapOf("Comédie" to 2))
        val rows = categoryShelves(categories, viewer, { kind, ids ->
            ids.associateWith { titles(kind, it).take(3) }
        }, ::titles)
        assertEquals(listOf("c", "b", "a"), rows.map { CatalogMenuIds.categoryId(it.menu) })
    }

    @Test
    fun emptySamplesKeepTheOriginalFallbackAndNeverReadPosters() = runTest {
        val rows = categoryShelves(choices, null, { _, _ -> emptyMap() }) { _, _ -> error("no previews") }
        val media = HomeMedia(items(Movies, "0/α").map { HomeCard.Title(it) })
        assertTrue(rows.isEmpty())
        assertEquals("À l’affiche", homeShelves(false, media, emptyList(), Mood.Any, null, rows).first().title)
    }
}
