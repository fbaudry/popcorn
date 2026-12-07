package com.popcorn.live.sports

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiverpoolCalendarTest {
    @Test
    fun usesClubKickoffAndShowsOfficialImageAndChannelFromTwentyMinutesBefore() {
        val html = """
            <script type="application/ld+json" id="fixtures-schema" async="">
            {
              "itemListElement": [
                {
                  "@type": "SportsEvent",
                  "startDate": "2026-11-22T16:30:00.000Z",
                  "url": "https://www.liverpoolfc.com/en/matches/mens-team/liverpool-v-manchester-united-english-premier-league-20261122",
                  "homeTeam": {"name": "Liverpool"},
                  "awayTeam": {"name": "Manchester United"}
                },
                {
                  "@type": "SportsEvent",
                  "eventStatus": "https://schema.org/EventPostponed",
                  "startDate": "2026-11-23T20:30:00.000Z",
                  "url": "https://www.liverpoolfc.com/en/matches/mens-team/postponed",
                  "homeTeam": {"name": "Liverpool"},
                  "awayTeam": {"name": "Everton"}
                }
              ]
            }
            </script>
        """.trimIndent()
        val event = checkNotNull(parseLiverpoolCalendar(html, Json { ignoreUnknownKeys = true }).single().poster())
        val opening = checkNotNull(sportsInstant("2026-11-22T16:10:00Z"))
        assertNull(event.phaseAt(opening - 1))
        assertEquals(SportsPhase.Upcoming, event.phaseAt(opening))
        assertEquals("Liverpool – Manchester United", event.title)
        assertEquals("CANAL+ FOOT", event.network)
        assertTrue(event.imageUrl.orEmpty().startsWith("https://thumb.canalplus.pro/"))
    }
}
