package com.popcorn.live.ui.home

import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.sports.SportsEvent
import com.popcorn.live.sports.SportsPhase
import com.popcorn.live.sports.SportsPoster
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.user.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeRailTest {
    @Test
    fun liveReturnFindsTheSameStreamAfterPromotionToLastChannel() {
        val first = LiveChannel(1, "Première", "1", null, "live", null, 0)
        val label = LiveChannel(2, "▬▬ FRANCE ▬▬", "1", null, "live", null, 1)
        val second = LiveChannel(3, "Deuxième", "1", null, "live", null, 2)
        val channels = listOf(label, first, second)
        val before = homeCards(null, channels, emptyList(), null)
        val after = homeCards(second, channels, emptyList(), null)

        assertEquals(listOf(HomeCard.Channel(first), HomeCard.Channel(second)), before)
        assertEquals(listOf(HomeCard.Channel(second), HomeCard.Channel(first)), after)
        assertEquals(0, homeFocusIndex(after, before[1].key, 1))
        assertEquals(listOf(HomeCard.Browse), homeCards(label, listOf(label), emptyList(), null))
    }

    @Test
    fun returningFromAnEpisodeKeepsItsSeriesAndShowsTheActualNewEpisode() {
        val movie = PlaybackProgress(
            LibraryItemKind.Movies, "42", null, "Le voyage", null, null, 70_000, 100_000, 5,
        )
        val original = PlaybackProgress(
            LibraryItemKind.Series, "7", "42", "Mer · S01 E09 · Le port", null, null, 60_000, 90_000, 2,
        )
        val next = original.copy(itemId = "8", title = "Mer · S01 E10 · Le départ", updatedAtMillis = 7)
        val before = homeCards(null, emptyList(), listOf(movie, original), null)
        val after = homeCards(null, emptyList(), listOf(next, movie), null)

        val index = homeFocusIndex(after, before[2].key, 2)
        assertEquals(1, index)
        val card = after[index] as HomeCard.Resume
        assertEquals(next, card.progress)
        assertEquals("Mer", card.title)
        assertEquals("S01 E10", card.caption)
        assertEquals("Série  ·  Saison 1  ·  Épisode 10", card.metadata)
        assertEquals("Le départ", card.episode)
    }

    @Test
    fun incompleteHistoryKeepsItsOriginalLabelAndFallsBackToANeighbourAfterCompletion() {
        val progress = PlaybackProgress(
            LibraryItemKind.Series, "9", "13", "Titre · Suite", null, null, 33_000, 0, 1,
        )
        val before = homeCards(null, emptyList(), listOf(progress), null)
        val resume = before[1] as HomeCard.Resume
        val after = homeCards(null, emptyList(), emptyList(), null)

        assertEquals("Titre · Suite", resume.title)
        assertEquals("Reprendre", resume.caption)
        assertNull(resume.episode)
        assertEquals(0, homeFocusIndex(after, resume.key, 1))
    }

    @Test
    fun sportShortcutRequiresAPlayableChannelAndDoesNotClaimAnUpcomingEventIsLive() {
        val channel = LiveChannel(9, "Sport", "1", null, "live", null, 0)
        val event = SportsEvent("a", "Finale", "Coupe", 1000L, 2000L)
        val poster = SportsPoster(event, SportsPhase.Upcoming, channel)
        val cards = homeCards(channel, listOf(channel), emptyList(), poster)

        assertEquals(listOf(HomeCard.Channel(channel), HomeCard.Channel(channel, poster)), cards)
        assertEquals("À venir", cards[1].caption)
        assertEquals(
            listOf(HomeCard.Channel(channel)),
            homeCards(channel, listOf(channel), emptyList(), poster.copy(channel = null)),
        )
    }
}
