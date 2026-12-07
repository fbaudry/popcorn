package com.popcorn.live.sports

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FootballCalendarsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun onlyConfirmedKnockoutFixturesGenerateCardsAndMergeWithTheClubCalendar() {
        val confirmed = """
            {
              "id": "123", "status": "UPCOMING",
              "round": { "mode": "KNOCKOUT" },
              "kickOffTime": { "dateTime": "2027-03-09T20:00:00Z" },
              "homeTeam": { "id": "52747", "internationalName": "Paris", "typeTeam": "DOMESTIC" },
              "awayTeam": { "id": "52280", "internationalName": "Arsenal", "typeTeam": "DOMESTIC" }
            }
        """.trimIndent()
        val undecided = """
            {
              "id": "456", "status": "UPCOMING",
              "kickOffTime": { "dateTime": "2027-03-09T20:00:00Z" },
              "homeTeam": { "id": "52747", "internationalName": "Paris", "typeTeam": "DOMESTIC" }
            }
        """.trimIndent()
        val calendar = parseChampionsLeagueCalendar("[$confirmed,$undecided]", json).single().event()
        val club = calendar.copy(id = "club:123", title = "Paris Saint-Germain – Arsenal")
        assertEquals("uefa:123", mergeFootballPosters(listOf(calendar, club)).single().id)
        assertEquals("Ligue des champions", calendar.subtitle)
        assertNull(calendar.phaseAt(calendar.startsAt - 20 * SPORTS_MINUTE - 1))
        assertEquals(SportsPhase.Upcoming, calendar.phaseAt(calendar.startsAt - 20 * SPORTS_MINUTE))
    }

    @Test
    fun canalChannelNeedsTheSameFrenchDateAndKickoff() {
        val schedule = parseCanalChampionsLeagueBroadcasts("""
            <h3>Mercredi 25 novembre 2026</h3>
            <p>21H00 :</p>
            <ul><li>- Paris SG &ndash; AS Rome sur CANAL+</li></ul>
        """.trimIndent())
        val kickoff = checkNotNull(sportsInstant("2026-11-25T20:00:00Z"))
        assertEquals("CANAL+", footballListing(schedule, "PSG", "AS Roma", kickoff)?.network)
        assertNull(footballListing(schedule, "PSG", "AS Roma", kickoff + 24 * 60 * SPORTS_MINUTE))
    }

    @Test
    fun nantesCalendarUsesFrenchTimeAndSkipsAllDayEntries() {
        val fixtures = parseClubIcalendar("""
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            UID:fc-nantes-grenoble
            DTSTART:20261123T204500
            SUMMARY:FC Nantes / Grenoble Foot
            DESCRIPTION:Ligue 2 / J13
            END:VEVENT
            BEGIN:VEVENT
            UID:fc-nantes-provisional
            DTSTART;VALUE=DATE:20261129
            SUMMARY:FC Nantes / TBD
            END:VEVENT
            END:VCALENDAR
        """.trimIndent(), nantes = true)
        assertEquals(sportsInstant("2026-11-23T19:45:00Z"), fixtures.single().startsAt)
        assertEquals("beIN SPORTS 1", fixtures.single().verifiedFrenchBroadcast()?.network)
    }
}
