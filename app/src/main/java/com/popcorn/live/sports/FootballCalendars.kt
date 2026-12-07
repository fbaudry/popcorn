package com.popcorn.live.sports

import com.popcorn.live.catalog.CatalogSearchQuery
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup

internal data class CalendarMatch(
    val id: String,
    val home: String,
    val away: String,
    val competition: String,
    val startsAt: Long,
    val live: Boolean = false,
    val crests: List<String> = emptyList(),
) {
    val key = Triple(clubName(home), clubName(away), sportsDay(startsAt, "Europe/Paris"))

    fun event() = SportsEvent(
        id = id,
        title = "$home – $away",
        subtitle = competition,
        startsAt = startsAt,
        endsAt = startsAt + 3 * 60 * SPORTS_MINUTE,
        confirmedLive = live,
        crests = crests,
    )
}

internal fun parseClubIcalendar(text: String, nantes: Boolean): List<CalendarMatch> {
    val zone = if (nantes) "Europe/Paris" else "UTC"
    val source = if (nantes) "nantes" else "city"
    return text.replace(Regex("""\r?\n[ \t]"""), "").split("BEGIN:VEVENT").drop(1).mapNotNull { item ->
        val fields = item.substringBefore("END:VEVENT").lineSequence().mapNotNull { line ->
            val separator = line.indexOf(':')
            if (separator < 0) null else
                line.substring(0, separator).substringBefore(';') to line.substring(separator + 1).trim()
        }.toMap()
        if (fields["STATUS"] == "CANCELLED") return@mapNotNull null
        val start = fields["DTSTART"]?.let { calendarInstant(it, zone) } ?: return@mapNotNull null
        val id = fields["UID"] ?: return@mapNotNull null
        val title = fields["SUMMARY"].orEmpty().replace("\\,", ",")
        val teams = title.substringBefore(" - ").split(if (nantes) " / " else " v ", limit = 2)
        if (teams.size != 2 || teams.any(String::isBlank)) return@mapNotNull null
        val competition = if (nantes) fields["DESCRIPTION"].orEmpty().substringBefore(" / ")
        else title.substringAfterLast(" - ", "")
        CalendarMatch("$source:$id", teams[0], teams[1], competition.ifBlank { "Football" }, start)
    }
}

private fun calendarInstant(value: String, zone: String): Long? {
    if (!Regex("""\d{8}T\d{6}Z?""").matches(value)) return null
    val date = value.removeSuffix("Z")
    val pos = ParsePosition(0)
    return SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.ROOT).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone(if (value.endsWith('Z')) "UTC" else zone)
    }.parse(date, pos)?.time?.takeIf { pos.index == date.length }
}

internal fun parseBarcelonaCalendar(html: String): List<CalendarMatch> =
    Jsoup.parse(html).select("a.fixture-result-list__link").mapNotNull { row ->
        if (row.selectFirst(".fixture-result-list__tbc-explainer") != null) return@mapNotNull null
        val start = row.selectFirst(".fixture-info__time[data-kickoff]")
            ?.attr("data-kickoff")?.toLongOrNull() ?: return@mapNotNull null
        val home = row.selectFirst(".fixture-info__name--home")?.text() ?: return@mapNotNull null
        val away = row.selectFirst(".fixture-info__name--away")?.text() ?: return@mapNotNull null
        val competition = row.selectFirst(".fixture-result-list__fixture-competition .fixture-result-list__name")
            ?.text() ?: "Football"
        val badges = row.select(".fixture-info__badge--home img, .fixture-info__badge--away img")
            .map { it.attr("src").removeSuffix(";").replace(Regex("^//"), "https://") }
            .filter { it.startsWith("https://") }.distinct().take(2)
        CalendarMatch("barca:" + row.attr("href").substringAfterLast('/'), home, away, competition, start, crests = badges)
    }.distinctBy(CalendarMatch::key)

internal fun parseParisCalendar(html: String): List<CalendarMatch> =
    Jsoup.parse(html).select("article[id^=fixture-card-]").mapNotNull { row ->
        val heading = row.selectFirst("h2")?.text()?.substringBefore(" - ") ?: return@mapNotNull null
        val teams = heading.split(" vs ", limit = 2)
        val start = row.selectFirst("time[datetime]")?.attr("datetime")?.let(::sportsInstant)
            ?: return@mapNotNull null
        if (teams.size != 2 || teams.any(String::isBlank)) return@mapNotNull null
        val competition = when {
            row.select("span").any { it.text() == "UCL" } -> "Ligue des champions"
            "Ligue 1" in row.text() -> "Ligue 1"
            else -> "Football"
        }
        val badges = row.select("img[alt$= logo]").map { it.attr("src") }
            .filter { it.startsWith("https://") }.distinct().take(2)
        CalendarMatch("psg:" + row.id(), teams[0], teams[1], competition, start, crests = badges)
    }

internal fun parseMadridLeagueCalendar(html: String, json: Json): List<CalendarMatch> =
    Jsoup.parse(html).select("script[type=application/ld+json]").mapNotNull { script ->
        val schema = json.decodeFromString<LeagueFixtureSchema>(script.data())
        if (schema.type != "SportsEvent") return@mapNotNull null
        val home = schema.homeTeam?.name ?: return@mapNotNull null
        val away = schema.awayTeam?.name ?: return@mapNotNull null
        val kickoff = schema.startDate ?: return@mapNotNull null
        if (kickoff.substringAfter('T').startsWith("00:00:00")) return@mapNotNull null
        val url = schema.url ?: return@mapNotNull null
        val competition = when {
            "laliga-ea-sports" in url -> "La Liga"
            "copa-del-rey" in url -> "Coupe du Roi"
            "supercopa" in url -> "Supercoupe d’Espagne"
            else -> return@mapNotNull null
        }
        val start = sportsInstant(kickoff) ?: return@mapNotNull null
        val badges = listOfNotNull(schema.homeTeam.image, schema.awayTeam.image).filter { it.startsWith("https://") }
        CalendarMatch("madrid:$url", home, away, competition, start, crests = badges)
    }

internal fun parseArsenalCalendar(body: String, json: Json): List<CalendarMatch> =
    json.decodeFromString<ArsenalResponse>(body).data?.fixturesByIds?.matches.orEmpty().mapNotNull { row ->
        if (row.liveData?.matchDetails?.matchStatus != "Fixture") return@mapNotNull null
        val match = row.matchInfo
        val start = sportsInstant(match.date.removeSuffix("Z") + "T" + match.time.orEmpty())
            ?: return@mapNotNull null
        if (match.contestant.size != 2) return@mapNotNull null
        CalendarMatch(
            "arsenal:${match.id}", match.contestant[0].name, match.contestant[1].name, match.competition.name, start,
            crests = match.contestant.mapNotNull { it.clubLogo?.takeIf { url -> url.startsWith("https://") } },
        )
    }

internal fun parseChampionsLeagueCalendar(body: String, json: Json): List<CalendarMatch> =
    json.decodeFromString<List<UefaMatch>>(body).mapNotNull { match ->
        if (match.status !in setOf("UPCOMING", "LIVE", "PLAYING")) return@mapNotNull null
        val home = match.homeTeam ?: return@mapNotNull null
        val away = match.awayTeam ?: return@mapNotNull null
        if (home.typeTeam != "DOMESTIC" || away.typeTeam != "DOMESTIC" ||
            home.id.isNullOrBlank() || away.id.isNullOrBlank() ||
            home.id !in uefaFollowedTeams && away.id !in uefaFollowedTeams &&
                listOf(home.internationalName, away.internationalName).none { it != null && clubName(it) == "nantes" }
        ) return@mapNotNull null
        val homeName = home.internationalName?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val awayName = away.internationalName?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val start = match.kickOffTime?.dateTime?.let(::sportsInstant) ?: return@mapNotNull null
        CalendarMatch("uefa:${match.id}", frenchClubName(homeName), frenchClubName(awayName),
            "Ligue des champions", start, live = match.status != "UPCOMING",
            crests = listOfNotNull(home.mediumLogoUrl, away.mediumLogoUrl).filter { it.startsWith("https://") },
        )
    }

private val uefaFollowedTeams = setOf("7889", "52747", "50051", "52280", "52919", "50080")
private fun frenchClubName(name: String): String = when (CatalogSearchQuery.normalize(name)) {
    "paris" -> "PSG"
    "man city" -> "Manchester City"
    "barcelona" -> "FC Barcelone"
    "b dortmund" -> "Borussia Dortmund"
    "psv" -> "PSV Eindhoven"
    "roma" -> "AS Roma"
    "club brugge" -> "Club Bruges"
    else -> name
}

@Serializable
private data class LeagueFixtureSchema(
    @SerialName("@type") val type: String? = null,
    val url: String? = null,
    val startDate: String? = null,
    val homeTeam: TeamName? = null,
    val awayTeam: TeamName? = null,
)

@Serializable private data class TeamName(val name: String, val image: String? = null, val clubLogo: String? = null)
@Serializable private data class ArsenalResponse(val data: ArsenalData? = null)
@Serializable private data class ArsenalData(val fixturesByIds: ArsenalFixtures? = null)
@Serializable private data class ArsenalFixtures(val matches: List<ArsenalMatch> = emptyList())
@Serializable private data class ArsenalMatch(val matchInfo: ArsenalMatchInfo, val liveData: ArsenalLive? = null)
@Serializable private data class ArsenalLive(val matchDetails: ArsenalMatchDetails? = null)
@Serializable private data class ArsenalMatchDetails(val matchStatus: String? = null)
@Serializable private data class ArsenalMatchInfo(
    val id: String, val date: String, val time: String? = null,
    val contestant: List<TeamName>, val competition: TeamName,
)

@Serializable private data class UefaMatch(
    val id: String, val status: String, val kickOffTime: UefaKickoff? = null,
    val homeTeam: UefaTeam? = null, val awayTeam: UefaTeam? = null,
)
@Serializable private data class UefaTeam(
    val id: String? = null, val internationalName: String? = null,
    val typeTeam: String? = null, val mediumLogoUrl: String? = null,
)
@Serializable private data class UefaKickoff(val dateTime: String? = null)
