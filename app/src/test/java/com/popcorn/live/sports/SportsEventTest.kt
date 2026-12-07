package com.popcorn.live.sports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SportsEventTest {
    @Test
    fun posterAppearsExactlyTwentyMinutesBeforeStartAndHidesAtEnd() {
        val start = 10_000_000L
        val event = SportsEvent("race", "GP de Las Vegas", "Formule 1 · Course", start, start + 60_000)
        assertNull(event.phaseAt(start - 20 * 60_000 - 1))
        assertEquals(SportsPhase.Upcoming, event.phaseAt(start - 20 * 60_000))
        assertEquals(SportsPhase.Scheduled, event.phaseAt(start))
        assertNull(event.phaseAt(start + 60_000))
        assertEquals(SportsPhase.Live, event.copy(confirmedLive = true).phaseAt(start))
    }

    @Test
    fun matchListingRequiresBothTeamsInOrderAndRejectsLaterRebroadcasts() {
        val start = 10_000_000L
        val listing = SportsListing("Liverpool vs Arsenal", start, "Canal+ France", "https://example.org/match.jpg")
        assertEquals(listing, footballListing(listOf(listing), "Liverpool", "Arsenal FC", start))
        assertNull(footballListing(listOf(listing), "Arsenal", "Liverpool", start))
        assertNull(footballListing(listOf(listing.copy(startsAt = start + 2 * 60 * 60_000)), "Liverpool", "Arsenal", start))
    }

    @Test
    fun stationMatchingKeepsDifferentChannelsDistinct() {
        assertEquals(networkKey("CANAL+ SPORT"), networkKey("FR | CANAL+ SPORT"))
        assertEquals(networkKey("CANAL+"), networkKey("Canal+ France"))
        assertEquals(networkKey("Ligue 1+2"), networkKey("LIGUE 1 PLUS 2"))
        assertEquals("canal plus live 2", networkKey("CANAL+ LIVE 2"))
    }

    @Test
    fun bothCalendarDateFormatsReferToTheSameInstant() {
        val start = 1_795_320_000_000L
        assertEquals(start, sportsInstant("2026-11-22T04:00:00Z"))
        assertEquals(start, sportsInstant("2026-11-22T05:00:00+01:00"))
    }
}
