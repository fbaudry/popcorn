package com.popcorn.live.ui.onboarding

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiereRankingTest {
    @Test
    fun returningFromDetailsKeepsTheDeckUntilRotationWithoutDelayingVotes() {
        val first = movie(1, "Estuaire", genre = "Romance")
        val opened = movie(2, "Les lunes", genre = "Science Fiction", kind = MediaKind.Series)
        val similar = movie(3, "Les anneaux", genre = "Sci-fi")
        val items = listOf(first, opened, similar)
        val session = PremiereSession(null) {}
        session.save(Premiere(surprise = 0, completed = true))
        val visit = HomeRankingHistory(session)
        fun order() = rankPremiere(items, checkNotNull(visit.viewer))
        val before = order()
        assertEquals(opened, before[1])
        session.visited(opened)
        val learned = checkNotNull(session.selection)
        assertEquals(listOf(opened.premiereId()), learned.history)
        assertEquals(similar, rankPremiere(items, learned).first())
        assertEquals(before, order())
        assertEquals(learned, HomeRankingHistory(session).viewer)
        session.save(learned.copy(ratings = mapOf(first.premiereId() to "no")))
        assertFalse(first in order())
        assertEquals(opened, order().first())
        visit.rotate()
        assertEquals(similar, order().first())
        session.save(learned.copy(learning = false, history = emptyList()))
        assertEquals(before, order())
    }

    @Test
    fun excludesHiddenGenresAndTitlesAcrossEditionsButKeepsRatingsEditableInCasting() {
        val no = movie(1, "|VFF| La nuit (2024)")
        val otherEdition = movie(2, "|VFQ| La nuit (2024)")
        val earlierWork = movie(3, "La nuit (1999)")
        val hiddenGenre = movie(4, "Masqué", genre = "Action & Horror")
        val missingGenre = movie(5, "Rubrique masquée", category = "q")
        val seen = movie(6, "Déjà vu")
        val candidates = listOf(no, otherEdition, earlierWork, hiddenGenre, missingGenre, seen)
        val categories = mapOf((MediaKind.Movies to "q") to "|FR| Films d’horreur")
        val draft = Premiere(
            genres = mapOf("Horreur" to -1),
            ratings = mapOf(no.premiereId() to "no", seen.premiereId() to "seen", hiddenGenre.premiereId() to "love"),
        )

        assertEquals(listOf(earlierWork.id), rankPremiere(candidates, draft, categories = categories).map { it.id })
        assertEquals(
            setOf(no.id, earlierWork.id, seen.id),
            rankPremiere(candidates, draft, casting = true, categories = categories).map { it.id }.toSet(),
        )
    }

    @Test
    fun usesGenreAliasCategoryAndFormatWithoutInventingMetadata() {
        val unknown = movie(1, "Premier", category = "other")
        val thriller = movie(2, "Le pont", genre = "Suspense, Comedia")
        val documentary = movie(3, "Le rivage", category = "nature", kind = MediaKind.Series)
        val draft = Premiere(
            interests = listOf("Documentaires"),
            genres = mapOf("Thriller" to 2),
            pace = "Un épisode",
            surprise = 0,
        )
        val categories = mapOf((MediaKind.Series to "nature") to "Documentaires nature")

        assertEquals(listOf(thriller, documentary, unknown), rankPremiere(listOf(unknown, thriller, documentary), draft, categories = categories))
        assertTrue(thriller.premiereMatches("Comédie"))
        assertTrue(documentary.premiereMatches("Documentaires", "Documentaires nature"))
        assertFalse(unknown.premiereMatches("Jeunesse", "La franchise"))
        assertTrue(premiereReason(thriller, draft).contains("adores"))
        assertEquals("Une idée pour ta prochaine découverte.", premiereReason(unknown, draft))
    }

    @Test
    fun learnsFromConsultedWorksOnlyWhenEnabled() {
        val other = movie(1, "Une autre formule", genre = "Romance")
        val consulted = movie(2, "La trajectoire", genre = "Science Fiction", kind = MediaKind.Series)
        val similar = movie(3, "Les anneaux", genre = "Sci-fi")
        val items = listOf(other, consulted, similar)
        val draft = Premiere(surprise = 0, history = listOf(consulted.premiereId()))

        assertEquals(similar, rankPremiere(items, draft).first())
        assertEquals(other, rankPremiere(items, draft.copy(learning = false)).first())
        assertTrue(premiereReason(similar, draft, relatedItems = items).contains("que tu as consulté"))
        assertFalse(premiereReason(similar, draft.copy(learning = false), relatedItems = items).contains("consulté"))
    }

    @Test
    fun usesRatedWorksForAffinityAndLessForRanking() {
        val neutral = movie(1, "Calme", genre = "Aventure")
        val more = movie(2, "Le choix", genre = "Drame")
        val similar = movie(3, "La colline", genre = "Drame")
        val less = movie(4, "Une autre envie", genre = "Drame")
        val draft = Premiere(surprise = 0, ratings = mapOf(more.premiereId() to "more", less.premiereId() to "less"))
        val items = listOf(neutral, more, similar, less)

        assertEquals(listOf(more, similar, neutral, less), rankPremiere(items, draft))
        assertTrue(premiereReason(similar, draft, relatedItems = items).contains("Le choix"))
    }

    @Test
    fun surpriseVariesLeadingSuggestionsAndPreservesTheExactCandidateSet() {
        val movies = (1..8).map { movie(it, "Titre $it", genre = if (it <= 6) "Drame" else "Comédie") }
        val series = (9..12).map { movie(it, "Série $it", genre = "Science-fiction", kind = MediaKind.Series) }
        val items = movies + series

        val safe = rankPremiere(items, Premiere(surprise = 0))
        val varied = rankPremiere(items, Premiere(surprise = 100))

        assertEquals(movies.take(3), safe.take(3))
        assertEquals(2, varied.take(3).map { it.kind }.distinct().size)
        assertEquals(3, varied.take(3).map { it.genre }.distinct().size)
        assertEquals(items.size, varied.size)
        assertEquals(items.toSet(), varied.toSet())
    }

    @Test
    fun prefersDeclaredLanguageAndLocaleWithoutExcludingUnknownTitles() {
        val unknown = movie(1, "Sans langue")
        val french = movie(2, "|VFF| Le retour")
        val quebec = movie(3, "|VFQ| Le retour")
        val english = movie(4, "|EN| The letters", category = "can")
        val items = listOf(unknown, french, quebec, english)

        assertEquals(french, rankPremiere(items, Premiere(surprise = 0)).first())
        assertEquals(quebec, rankPremiere(items, Premiere(surprise = 0, prefs = listOf(3, 0, 1, 0, 0, 0))).first())
        assertEquals(
            english,
            rankPremiere(
                items, Premiere(surprise = 0, prefs = listOf(3, 1, 4, 0, 2, 0)),
                categories = mapOf((MediaKind.Movies to "can") to "Canada | Cinéma"),
            ).first(),
        )
        assertTrue(unknown in rankPremiere(items, Premiere()))
    }

    @Test
    fun keepsPreferredCardsFirstEvenWhenAnotherLanguageMatchesTheFavoriteGenre() {
        val local = (11..16).map { movie(it, "Titre $it", category = "opaque") }
        val other = (1..9).map { movie(it, "[ES] Ailleurs $it", genre = "Action", category = "opaque") }
        val subtitles = movie(91, "[VOSTFR] Original", genre = "Action", category = "opaque")
        val unknown = movie(92, "[MULTI] Monde", genre = "Action", category = "opaque")
        val items = other + subtitles + unknown + local
        val names = mapOf((MediaKind.Movies to "opaque") to "[FR] Films")
        val draft = Premiere(surprise = 100, genres = mapOf("Action" to 2))
        val ranked = rankPremiere(items, draft, categories = names)
        assertTrue(ranked.take(4).all { it in local })
        assertEquals(items.toSet(), ranked.toSet())
        val spanish = draft.withPreference(1, 2)
        assertTrue(rankPremiere(items, spanish, categories = names).take(4).all { it in other })
        val any = draft.withPreference(1, 5).withPreference(2, 4)
        assertEquals(5, any.discoveryLanguage)
        assertTrue(rankPremiere(items, any, categories = names).first() in other)
        assertEquals(0, any.withPreference(4, 0).discoveryLanguage)
        val less = draft.withOpinion(local.first().premiereId(), "less")
        assertTrue(local.first() !in rankPremiere(items, less, categories = names).take(4))
    }

    @Test
    fun sortsStationsBySpokenLanguageCountryAndSelectedOrderWithOneEditionEach() {
        val french = station(1, "La Une HD", "fr", language = "fra")
        val canadian = station(2, "La Une FHD", "ca", language = "fra")
        val belgian = station(3, "La Deux", "be", language = "fra")
        val english = station(4, "The Channel", "ca", language = "eng")
        val news = station(5, "Actualités", "ca", language = "fra")
        val items = listOf(french, canadian, belgian, english, news)
        val categories = mapOf("fr" to "France", "ca" to "Canada", "be" to "Belgique")
        val draft = Premiere(prefs = listOf(3, 0, 1, 0, 2, 0))

        assertEquals(listOf(2, 5, 3, 4), premiereStations(items, draft, categoryNames = categories).map { it.streamId })
        assertEquals(
            listOf(3, 1, 5),
            premiereStations(items, draft.copy(channels = listOf(3, 1)), limit = 3, categoryNames = categories).map { it.streamId },
        )
    }

    @Test
    fun prefersSelectedSportsAndClubsWhileOmittingHeadingsAndInactiveFeeds() {
        val generic = station(1, "Une chaîne généraliste", theme = "Généralistes")
        val sport = station(2, "Le sport", theme = "Sport")
        val team = station(3, "Football · Paris Saint-Germain", theme = "Sport")
        val otherTeam = station(4, "Football · Psgab", theme = "Sport")
        val header = station(5, "Bouquet sport", theme = "Sport").copy(sectionHeader = true)
        val legacyHeader = station(6, "▬▬ Sport ▬▬")
        val radio = station(7, "Sport audio").copy(streamType = "radio_streams")
        val placeholder = station(8, "LIVE EVENT 1")
        val replay = station(9, "Football · PSG +1", theme = "Sport")
        val items = listOf(generic, sport, team, otherTeam, header, legacyHeader, radio, placeholder, replay)
        val draft = Premiere(interests = listOf("Sport"), sports = listOf(0), clubs = mapOf(0 to listOf("PSG")))

        val ranked = premiereStations(items, draft).map { it.streamId }

        assertEquals(team.streamId, ranked.first())
        assertTrue(ranked.indexOf(team.streamId) < ranked.indexOf(otherTeam.streamId))
        assertTrue(listOf(5, 6, 7, 8, 9).none { it in ranked })
        assertEquals(replay, premiereStations(items, draft.copy(channels = listOf(replay.streamId))).first())
    }

    @Test
    fun keepsSelectionAndPreferredVariantInACatalogOfOneHundredThousandStreams() {
        val catalog = (1..100_000).map { id ->
            val sameStation = id / 2
            val quality = if (id % 2 == 0) "HD" else "FHD"
            station(id, "|FR| Chaîne $sameStation $quality")
        }
        val returned = premiereStations(catalog, Premiere(channels = listOf(100_000)), limit = 12)

        assertEquals(12, returned.size)
        assertEquals(100_000, returned.first().streamId)
        assertTrue(returned.drop(1).all { it.name.endsWith("FHD") })
        assertEquals(12, returned.map { it.name.substringBeforeLast(' ') }.distinct().size)
    }

    @Test
    fun providerKeysAreOpaqueAndScopedByKindAndItemSignalsWin() {
        for (key in listOf("1", "fr-57/x", "Ω|A")) {
            val foreign = movie(91, "|EN| Other", category = key, genre = "Action")
            val local = movie(92, "|VFF| Autre titre", category = "inconnu", genre = "Action")
            val show = movie(93, "Une série", category = key).copy(kind = MediaKind.Series)
            val catalogue = listOf(foreign, local, show)
            val labels = mapOf((MediaKind.Movies to key) to "|FR| Horreur", (MediaKind.Series to key) to "Comédie")
            val result = rankPremiere(catalogue, Premiere(genres = mapOf("Horreur" to -1), surprise = 0), categories = labels)
            assertEquals(local, result.first())
            assertEquals(catalogue.toSet(), result.toSet())
            assertTrue(show.premiereMatches("Comédie", labels[show.kind to key]))
            assertFalse(foreign.premiereMatches("Horreur", labels[foreign.kind to key]))
            assertFalse(foreign.copy(genre = "Inconnu").premiereMatches("Horreur", labels[foreign.kind to key]))
        }
    }

    @Test
    fun boundedShortlistMatchesFullRankingWithLateVariantsAndPinnedStations() {
        val catalog = (1..200).map { station(it, "Station numéro $it HD") } +
            listOf(station(201, "Station numéro 1 FHD"), station(202, "Station numéro 5 FHD"))
        val draft = Premiere(channels = listOf(199, 198))
        val all = premiereStations(catalog, draft, limit = catalog.size)
        assertEquals(listOf(199, 198), all.take(2).map { it.streamId })
        for (limit in listOf(1, 4, 12, 100)) {
            assertEquals(all.take(limit), premiereStations(catalog, draft, limit = limit))
        }
        var visits = 0
        premiereStations(catalog, draft) { visits++ }
        assertEquals(4, visits)
    }

    private fun movie(
        id: Int,
        name: String,
        genre: String? = null,
        category: String = "",
        kind: MediaKind = MediaKind.Movies,
    ) = MediaItem(id, kind, name, category, null, null, genre, null, null, null, id)

    private fun station(id: Int, name: String, category: String = "", language: String? = null, theme: String? = null) =
        LiveChannel(id, name, category, null, "live", null, id, popcornCategory = theme, popcornLanguage = language)
}
