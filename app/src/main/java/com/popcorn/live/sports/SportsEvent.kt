package com.popcorn.live.sports

import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveChannelOrganization
import com.popcorn.live.catalog.LiveChannelOrganization.Section
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

internal const val SPORTS_MINUTE = 60_000L
private const val sportsLead = 20 * SPORTS_MINUTE

enum class SportsPhase { Upcoming, Live, Scheduled }

data class SportsEvent(
    val id: String,
    val title: String,
    val subtitle: String,
    val startsAt: Long,
    val endsAt: Long,
    val confirmedLive: Boolean = false,
    val network: String? = null,
    val imageUrl: String? = null,
    val crests: List<String> = emptyList(),
) {
    fun phaseAt(now: Long): SportsPhase? = when {
        confirmedLive && now >= startsAt - sportsLead -> SportsPhase.Live
        now < startsAt - sportsLead || now >= endsAt -> null
        now < startsAt -> SportsPhase.Upcoming
        else -> SportsPhase.Scheduled
    }
}

internal data class SportsPoster(val event: SportsEvent, val phase: SportsPhase, val channel: LiveChannel?)

internal data class SportsListing(
    val eventName: String,
    val startsAt: Long,
    val network: String?,
    val imageUrl: String?,
)

internal fun footballListing(
    listings: List<SportsListing>,
    home: String,
    away: String,
    startsAt: Long,
): SportsListing? {
    val names = listOf(home, away).map(::clubName)
    return listings.firstOrNull { listing ->
        val participants = listing.eventName.split(Regex("""\s+(?:vs\.?|v\.?|[-–])\s+""", RegexOption.IGNORE_CASE))
        participants.map(::clubName) == names && abs(listing.startsAt - startsAt) <= 5 * SPORTS_MINUTE
    }
}

internal fun clubName(name: String): String {
    val normalized = CatalogSearchQuery.normalize(name).removePrefix("fc ").removeSuffix(" fc")
    return when (normalized) {
        "paris saint germain", "paris sg", "paris" -> "psg"
        "man city" -> "manchester city"
        "man utd" -> "manchester united"
        "barca", "barcelone" -> "barcelona"
        "dortmund", "b dortmund" -> "borussia dortmund"
        "as rome", "roma" -> "as roma"
        "naples" -> "napoli"
        "psv" -> "psv eindhoven"
        "bruges", "club brugge" -> "club bruges"
        "grenoble foot", "grenoble foot 38" -> "grenoble"
        "newcastle" -> "newcastle united"
        else -> normalized
    }
}

internal fun sportsBroadcastChannels(organization: LiveChannelOrganization): Map<String, LiveChannel> =
    listOf(Section.Sport, Section.Events, Section.France)
        .flatMap(organization::groups)
        .asReversed()
        .associate { networkKey(it.channel.name) to it.channel }

internal fun networkKey(name: String): String =
    CatalogSearchQuery.normalize(name.replace("+", " plus "))
        .replace(Regex("""^(?:fr|france) """), "")
        .replace(Regex(""" (?:fr|france)$"""), "")
        .replace(Regex("""^canal(?: plus)?(?= |$)"""), "canal plus")
        .replace(Regex("""^ligue 1 (?:plus )?(?=\d|$)"""), "ligue 1 plus ")
        .trim()

internal fun sportsDay(at: Long, zone: String): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
        timeZone = TimeZone.getTimeZone(zone)
    }.format(Date(at))

internal fun sportsInstant(value: String): Long? {
    val normalized = value.trim().replace(' ', 'T')
        .replace(Regex("""(?<=:\d{2})\.\d+(?=Z|[+-]|$)"""), "")
        .removeSuffix("Z")
        .replace(Regex("""([+-]\d{2}):(\d{2})$"""), "$1$2")
    val withOffset = if (normalized.length == 19) normalized + "+0000" else normalized
    val position = ParsePosition(0)
    return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT).apply {
        isLenient = false
    }.parse(withOffset, position)?.time?.takeIf { position.index == withOffset.length }
}

internal fun mergeFootballPosters(events: List<SportsEvent>): List<SportsEvent> =
    events.groupBy { event ->
        val teams = event.title.split(" – ", limit = 2).map(::clubName)
        teams to sportsDay(event.startsAt, "Europe/Paris")
    }.values.map { matches ->
        val preferred = matches.first()
        preferred.copy(
            confirmedLive = matches.any { it.confirmedLive },
            network = matches.firstNotNullOfOrNull { it.network },
            imageUrl = matches.firstNotNullOfOrNull { it.imageUrl },
            crests = matches.firstOrNull { it.crests.size == 2 }?.crests.orEmpty(),
        )
    }
