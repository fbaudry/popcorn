package com.popcorn.live.ui.home

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.navigation.AppSection
import com.popcorn.live.ui.onboarding.CategoryNames
import com.popcorn.live.ui.onboarding.Premiere
import com.popcorn.live.ui.onboarding.withPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMoodsTest {
    private fun title(id: Int, genre: String? = null, kind: MediaKind = MediaKind.Movies) = HomeCard.Title(
        MediaItem(id, kind, "Titre $id", "group-$id", null, null, genre, null, null, null, id),
    )

    private fun HomeMedia.discover(pair: Pair<Mood, Mood>?, categories: CategoryNames = emptyMap()) =
        homeShelves(true, this, emptyList(), Mood.Any, pair, moods = HomeMoods(mixed, categories))

    @Test
    fun changingDirectoryReplacesTheMoodIndexEvenWhenTheTitleOrderIsUnchanged() {
        val movie = title(1)
        val media = HomeMedia(listOf(movie))
        val key = movie.item.kind to movie.item.categoryId
        for (profile in listOf(null, Premiere())) {
            val (before, comedy) = media.withPreferences(profile, mapOf(key to "Comédie"))
            val (after, thriller) = media.withPreferences(profile, mapOf(key to "Thriller"))
            assertEquals(before.movies, after.movies)
            assertTrue(comedy.matches(before.movies.single(), Mood.Laugh))
            assertTrue(thriller.matches(after.movies.single(), Mood.Thrill))
            assertFalse(thriller.matches(after.movies.single(), Mood.Laugh))
        }
    }

    @Test
    fun allSixteenPairsUseCategoryCluesWhenNoMovieHasAGenre() {
        val labels = mapOf(
            Mood.Escape to "Science-fiction", Mood.Laugh to "Comédies",
            Mood.Thrill to "Policiers", Mood.Feel to "Romances",
        )
        val films = (1..8).map { title(it) }
        val names = films.associate { card ->
            val label = labels.values.elementAt((card.item.id - 1) % labels.size)
            (card.item.kind to card.item.categoryId) to "FR | Films · $label"
        }
        val media = HomeMedia(films)
        val distinct = mutableSetOf<List<HomeCard>>()
        for ((a, first) in labels.keys.withIndex()) for ((b, second) in labels.keys.withIndex()) {
            val duo = media.discover(first to second, names).first()
            val expected = if (a == b) listOf(films[a], films[a + 4])
                else listOf(films[a], films[b], films[a + 4], films[b + 4])
            assertEquals("$first + $second", expected, duo.collection)
            assertEquals(listOf(HomeCard.Pairing) + expected + HomeCard.More(AppSection.Movies), duo.cards)
            distinct.add(duo.collection)
        }
        assertEquals(16, distinct.size)
    }

    @Test
    fun explicitGenreWinsEvenWhenUnknownAndTheRightMediaKindOwnsTheCategory() {
        val movies = listOf(title(1, "Comedy"), title(2, "Documentaire"), title(3, "   "), title(4))
        val series = title(4, kind = MediaKind.Series)
        val media = HomeMedia(movies, listOf(series))
        val names = movies.associate { (it.item.kind to it.item.categoryId) to "Thriller" } +
            ((MediaKind.Series to series.item.categoryId) to "IT | Commedia")
        val rows = media.discover(Mood.Laugh to Mood.Laugh, names)
        assertEquals(listOf(movies[0]), rows.first().collection)
        assertEquals(listOf(movies[0], series), rows.single { it.mood == Mood.Laugh }.collection)
        assertEquals(movies.drop(2), rows.single { it.mood == Mood.Thrill }.collection)
    }

    @Test
    fun noCategoryAndGenericOrAmbiguousNamesKeepThePoolWithoutClaimingAMatch() {
        val names = listOf("France", "US | 4K", "Plateforme+", "Comedy Central", "Action Max",
            "Tous · Aventure / Action / Comédie / Romance")
        val movies = names.indices.map { title(it) }
        val categories = movies.associate { (it.item.kind to it.item.categoryId) to names[it.item.id] }
        for (directory in listOf(emptyMap(), categories)) {
            val rows = HomeMedia(movies).discover(Mood.Thrill to Mood.Laugh, directory)
            assertEquals(movies, rows.first().collection)
            assertFalse(rows.first().paired)
            assertEquals("À deux · Aucun indice pour ces envies", rows.first().title)
            assertTrue(rows.none { it.mood != Mood.Any })
        }
    }

    @Test
    fun intersectionPreservesRankAndCompromiseAlternatesWithoutDroppingTheLongerSide() {
        val movies = listOf(title(7, "Action"), title(2, "Policier"), title(1, "Thriller"), title(6, "Sitcom"))
        val both = listOf(title(9, "Comedy, Crime"), title(5, "Comédie policière"))
        val picks = (movies + both).suggestions(Mood.Thrill, Mood.Laugh)
        assertEquals(both, picks)
        assertEquals(listOf(movies[0], movies[3], movies[1], movies[2]),
            movies.suggestions(Mood.Thrill, Mood.Laugh))
        assertEquals(listOf(movies[3]), movies.suggestions(Mood.Laugh, Mood.Feel))
        assertEquals(movies, movies.suggestions(Mood.Escape, Mood.Feel))
    }

    @Test
    fun seriesBackUpMoviesAndTheTicketUsesTheSameCategorySignals() {
        val shows = (1..3).map { title(it, kind = MediaKind.Series) }
        val names = mapOf((MediaKind.Series to shows[1].item.categoryId) to "Aventure / Comédie")
        val media = HomeMedia(series = shows)
        val duo = media.discover(Mood.Escape to Mood.Laugh, names).first()
        assertEquals(AppSection.Series, duo.section)
        assertEquals(listOf(shows[1]), duo.collection)
        assertTrue(duo.paired)
        val moods = HomeMoods(shows, names)
        assertEquals(duo.collection, shows.suggestions(Mood.Escape, moods = moods))
        assertEquals(shows, shows.suggestions(Mood.Any, moods = moods))
        assertTrue(media.discover(null, names).first().title.endsWith("une série"))
        assertTrue(homeShelves(true, media, emptyList(), Mood.Short, null, moods = moods).none { it.id == "duo" })
    }

    @Test
    fun adjacentThemesVaryTheFirstFourKeepingTheCompleteCollectionAndDuo() {
        val movies = (1..12).map { title(it, "Aventure, Comédie") }
        val rows = HomeMedia(movies).discover(Mood.Escape to Mood.Laugh)
        assertEquals(movies, rows.first().collection)
        val escape = rows.single { it.mood == Mood.Escape }
        val laugh = rows.single { it.mood == Mood.Laugh }
        assertTrue(escape.cards.take(4).intersect(laugh.cards.take(4).toSet()).isEmpty())
        for (shelf in listOf(escape, laugh)) {
            assertEquals(movies.size, shelf.collection.size)
            assertEquals(movies.toSet(), shelf.collection.toSet())
            assertEquals(shelf.collection.take(8), shelf.cards.dropLast(1))
            assertEquals(HomeCard.More(AppSection.Movies), shelf.cards.last())
        }
    }

    @Test
    fun smallCatalogKeepsItsBestRankedRepeatsAndChangingThePairReturnsToTheFirstTitle() {
        val movies = (1..6).map { title(it, if (it <= 4) "Comédie, Aventure" else "Romance") }
        val media = HomeMedia(movies)
        val original = media.discover(Mood.Laugh to Mood.Escape).first()
        val places = HomePlaces()
        places.select(original, 4)
        assertEquals(movies.take(2) + movies.drop(4) + movies.slice(2..3), movies.variedAfter(HomeShelf("Avant", movies)))
        assertEquals(movies.take(3), movies.take(3).variedAfter(original))
        val newChoice = media.discover(Mood.Laugh to Mood.Feel)
        val compromise = newChoice.first()
        assertFalse(compromise.paired)
        assertEquals("À deux · Une idée chacun", compromise.title)
        places.selectDuoResult()
        assertEquals(compromise, newChoice[places.row(newChoice)])
        assertEquals(1, places.position(compromise).column)
        assertEquals(compromise.collection.first().key, places.position(compromise).key)
    }
}
