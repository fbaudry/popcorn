package com.popcorn.live.sports

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.jsoup.Jsoup

internal const val CHAMPIONS_LEAGUE_TV_URL =
    "https://www.canalplus.com/articles/sports/ligue-des-champions-chaines-heures-le-programme-tv-des-prochains-matches"

internal fun parseCanalChampionsLeagueBroadcasts(html: String): List<SportsListing> {
    val datePattern = Regex("""\b(\d{1,2} [\p{L}]+ \d{4})$""")
    val timePattern = Regex("""^(\d{1,2})[Hh:](\d{2})\s*:?$""")
    val fixturePattern = Regex("""^[-–]?\s*(.+?)\s+[-–]\s+(.+?)\s+sur\s+(CANAL\+(?:\s+[^:]+)?)$""", RegexOption.IGNORE_CASE)
    var date: String? = null
    var kickoff: Long? = null
    return Jsoup.parse(html).select("h2, h3, p, li").mapNotNull { entry ->
        val text = entry.text()
        when (entry.tagName()) {
            "h2", "h3" -> {
                date = datePattern.find(text)?.groupValues?.get(1)
                kickoff = null
                null
            }
            "p" -> {
                kickoff = timePattern.matchEntire(text)?.let { time ->
                    date?.let { day ->
                        val value = "$day ${time.groupValues[1]}:${time.groupValues[2]}"
                        val position = ParsePosition(0)
                        SimpleDateFormat("d MMMM yyyy H:mm", Locale.FRANCE).apply {
                            isLenient = false
                            timeZone = TimeZone.getTimeZone("Europe/Paris")
                        }.parse(value, position)?.time?.takeIf { position.index == value.length }
                    }
                }
                null
            }
            else -> {
                val time = kickoff ?: return@mapNotNull null
                val match = fixturePattern.matchEntire(text) ?: return@mapNotNull null
                SportsListing("${match.groupValues[1]} vs ${match.groupValues[2]}", time, match.groupValues[3], null)
            }
        }
    }
}

internal fun CalendarMatch.verifiedFrenchBroadcast(): SportsListing? {
    val day = key.third
    val channel = when {
        key == Triple("nantes", "grenoble", "2026-11-23") -> "beIN SPORTS 1"
        key == Triple("ogc nice", "psg", "2026-11-21") || key == Triple("nice", "psg", "2026-11-21") -> "Ligue 1+ 2"
        day == "2026-11-21" && key.first == "manchester city" && key.second == "fulham" -> "CANAL+ FOOT"
        day == "2026-11-21" && key.first == "newcastle united" && key.second == "arsenal" -> "CANAL+ FOOT"
        day == "2026-11-29" && key.first == "arsenal" && key.second == "manchester city" -> "CANAL+ FOOT"
        else -> null
    }
    val asset = when {
        channel == "Ligue 1+ 2" -> "https://s3.eu-west-3.amazonaws.com/ligue1.image/cms/161126_wahi_1_4923f0a46c.webp"
        id == "uefa:2049634" ->
            "https://thumb.canalplus.pro/http/unsafe/1200x630/filters:quality(80)/" +
                "canalplus-cdn.canal-plus.io/p1/unit/48659114/canal-ouah/STD169/" +
                "1321224_177_S16_UEFAChampionsLeague2026-2027-D5-ParisSaint-Germain-Roma-25-11-26-KGTs"
        else -> null
    }
    if (channel == null && asset == null) return null
    return SportsListing("$home vs $away", startsAt, channel, asset)
}
