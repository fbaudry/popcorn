package com.popcorn.live.ui.onboarding

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PremiereCreditsTest {
    private val page = PremierePage("reveal", emptyList(), Premiere())

    @Test
    fun firstChoiceAndTopTwoVisibleGenresLeadTheReel() {
        val titles = (1..12).map { id ->
            MediaItem(id, MediaKind.Movies, "Titre $id", "1", "https://example.test/$id", null, null, null, null, null, id)
        }
        val credits = premiereCredits(
            page.copy(
                draft = Premiere(
                    interests = listOf("Cinéma"),
                    genres = linkedMapOf("A" to -1, "B" to 1, "C" to 2, "D" to 1),
                ),
                selected = listOf(titles[3], titles[1].copy(posterUrl = " ")), titles = titles,
            ),
        )
        assertEquals("Tes genres" to "C & B", credits.opening)
        assertEquals("Ta sélection" to "Titre 4", credits.feature)
        assertEquals(listOf(4, 1, 2, 3, 5, 6, 7, 8).map { "https://example.test/$it" }, credits.posters)
    }

    @Test
    fun teamThenChosenStationThenPaceWhenThereAreNoTitles() {
        val draft = Premiere(
            theme = 3, interests = listOf("Sport"), sports = listOf(2),
            clubs = mapOf(2 to listOf("Équipe")), channels = listOf(20, 10),
        )
        val stations = listOf(10, 20).map { LiveChannel(it, "Chaîne $it", "1", null, "live", null, it) }
        val team = premiereCredits(page.copy(draft = draft, channels = stations))
        assertEquals("Tes univers" to "Sport", team.opening)
        assertEquals("Au premier rang" to "Équipe", team.feature)
        val station = premiereCredits(page.copy(draft = draft.copy(sports = emptyList()), channels = stations))
        assertEquals("En premier sur ton écran" to "Chaîne 20", station.feature)
        val fallback = premiereCredits(page.copy(draft = Premiere(theme = 3)))
        assertEquals("Ton univers" to "Cosmos", fallback.opening)
        assertEquals("À ton rythme" to "Au feeling", fallback.feature)
        assertEquals(emptyList<String>(), fallback.posters)
    }
}
