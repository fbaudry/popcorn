package com.popcorn.live.sports

import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val LIVERPOOL_CALENDAR_URL = "https://www.liverpoolfc.com/matches/mens-team/fixtures"

private val fixturesSchema = Regex(
    """<script\b(?=[^>]*\bid=["']fixtures-schema["'])[^>]*>(.*?)</script>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)

internal fun parseLiverpoolCalendar(html: String, json: Json): List<LiverpoolFixture> {
    val schema = fixturesSchema.find(html)?.groupValues?.get(1)
        ?: throw IOException("Calendrier officiel de Liverpool indisponible")
    return json.decodeFromString<LiverpoolSchedule>(schema).itemListElement.filter {
        it.eventStatus?.substringAfterLast('/') !in setOf("EventCancelled", "EventPostponed")
    }.distinctBy { it.url }
}

@Serializable
private data class LiverpoolSchedule(val itemListElement: List<LiverpoolFixture>)

@Serializable
internal data class LiverpoolFixture(
    val url: String,
    val startDate: String? = null,
    val homeTeam: LiverpoolTeam,
    val awayTeam: LiverpoolTeam,
    val eventStatus: String? = null,
) {
    fun poster(): SportsEvent? {
        val start = startDate?.let(::sportsInstant) ?: return null
        val matchPath = url.substringAfterLast('/')
        val verifiedBroadcast = matchPath == "liverpool-v-manchester-united-english-premier-league-20261122"
        return SportsEvent(
            id = "liverpool:$matchPath",
            title = "${homeTeam.name} – ${awayTeam.name}",
            subtitle = if (verifiedBroadcast) "Premier League" else "Football",
            startsAt = start,
            endsAt = start + 3 * 60 * SPORTS_MINUTE,
            network = if (verifiedBroadcast) "CANAL+ FOOT" else null,
            imageUrl = if (verifiedBroadcast) LIVERPOOL_MAN_UTD_IMAGE else null,
        )
    }
}

@Serializable
internal data class LiverpoolTeam(val name: String)

// Artwork and CANAL+ FOOT listing published by the French broadcaster for this match.
private const val LIVERPOOL_MAN_UTD_IMAGE =
    "https://thumb.canalplus.pro/http/unsafe/1200x630/filters:quality(80)/" +
        "mht.images.prod.siec.canal.aws.io-cplus.net/program/1321225/104/" +
        "1321225_104-4c5a2139-c4d0-40a0-a016-fb6bbeee8415.jpg"
