package com.popcorn.live.sports

import com.popcorn.live.catalog.CatalogSearchQuery
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request

class SportsRepository(
    private val client: OkHttpClient,
    private val json: Json,
    private val dispatcher: CoroutineDispatcher,
    private val footballKey: String,
    private val listingsKey: String,
) {
    private val scheduleLock = Mutex()
    private var raceSchedules = emptyMap<String, List<Race>>()
    private var racingRefreshAt = Long.MIN_VALUE
    private val listingsCache = mutableMapOf<ListingQuery, CachedListings>()
    private val listingsLock = Mutex()
    private val liverpoolLock = Mutex()
    private var liverpoolFixtures = emptyList<LiverpoolFixture>()
    private var liverpoolRefreshAt = Long.MIN_VALUE
    private val fixturesLock = Mutex()
    private val fixturesCache = mutableMapOf<String, CachedFixtures>()

    private val officialLock = Mutex()
    private val officialCache = mutableMapOf<String, Pair<Long, List<CalendarMatch>>>()
    private var canalCache: CachedListings? = null

    suspend fun load(now: Long): List<SportsEvent> = withContext(dispatcher) {
        coroutineScope {
            val football = async { loadAvailable { football(now) }.orEmpty() }
            val liverpool = async { loadAvailable { liverpool(now) }.orEmpty() }
            val officialFootball = async { officialFootball(now) }
            val racing = async { loadAvailable { racing(now) }.orEmpty() }
            mergeFootballPosters(officialFootball.await() + liverpool.await() + football.await()) + racing.await()
        }
    }

    private suspend fun officialFootball(now: Long): List<SportsEvent> = coroutineScope {
        val year = sportsDay(now, "Europe/Paris").take(4).toInt()
        val month = sportsDay(now, "Europe/Paris").substring(5, 7).toInt()
        val season = if (month >= 7) year else year - 1
        val from = sportsDay(now - 4 * 60 * SPORTS_MINUTE, "UTC")
        val to = sportsDay(now + 20 * SPORTS_MINUTE, "UTC")
        val parisDay = sportsDay(now, "Europe/Paris")
        val feeds = listOf(
            async {
                calendar("uefa:$from:$to", now, 2) {
                    val url = "https://match.uefa.com/v5/matches".toHttpUrl().newBuilder()
                        .addQueryParameter("competitionId", "1")
                        .addQueryParameter("seasonYear", (season + 1).toString())
                        .addQueryParameter("phase", "TOURNAMENT")
                        .addQueryParameter("order", "ASC").addQueryParameter("offset", "0").addQueryParameter("limit", "100")
                        .addQueryParameter("fromDate", from).addQueryParameter("toDate", to)
                        .build()
                    parseChampionsLeagueCalendar(read(url.toString()), json)
                }
            },
            async {
                calendar("nantes:$season", now) {
                    val shortSeason = (season % 100) * 100 + (season + 1) % 100
                    parseClubIcalendar(read("https://www.fcnantes.com/calendrierfcn$shortSeason.ics"), nantes = true)
                }
            },
            async {
                calendar("psg", now) {
                    parseParisCalendar(read("https://www.psg.fr/football-masculin/calendrier"))
                }
            },
            async {
                calendar("real", now) {
                    parseMadridLeagueCalendar(read("https://www.laliga.com/en-US/clubs/real-madrid/next-matches"), json)
                }
            },
            async {
                calendar("barca", now) {
                    parseBarcelonaCalendar(read("https://www.fcbarcelona.com/en/football/first-team/schedule"))
                }
            },
            async {
                calendar("arsenal:${parisDay.take(7)}", now) {
                    val payload = buildJsonObject {
                        put("query", ARSENAL_FIXTURES_QUERY)
                        put("variables", buildJsonObject { put("date", parisDay) })
                    }
                    val request = Request.Builder().url("https://afc-prd.graph.arsenal.com/graphql")
                        .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
                    parseArsenalCalendar(read(request), json)
                }
            },
            async {
                calendar("city", now) {
                    parseClubIcalendar(
                        read("https://api-prod.mancity.com/fixturecalendars/v1/DownloadCalendar?calendar=mens&lang=en"),
                        nantes = false,
                    )
                }
            },
        )
        val active = feeds.flatMap { it.await() }.filter { it.event().phaseAt(now) != null }
            .distinctBy(CalendarMatch::key)
        active.map { match ->
            val verified = match.verifiedFrenchBroadcast()
            val canalListings = if (match.competition.contains("champions", ignoreCase = true)) {
                canalBroadcasts(now)
            } else emptyList()
            val official = footballListing(canalListings, match.home, match.away, match.startsAt)
            val listed = footballListing(listings(match.startsAt, "Soccer", now), match.home, match.away, match.startsAt)
            val spanishServices = if (match.competition in setOf("La Liga", "LaLiga") && season in 2026..2028) {
                "DAZN / Disney+"
            } else null
            match.event().copy(
                network = official?.network ?: verified?.network ?: spanishServices ?: listed?.network,
                imageUrl = verified?.imageUrl ?: listed?.imageUrl,
            )
        }
    }

    private suspend fun calendar(
        id: String,
        now: Long,
        minutes: Int = 15,
        fetch: () -> List<CalendarMatch>,
    ): List<CalendarMatch> {
        officialLock.withLock {
            officialCache.entries.removeAll { it.value.first <= now }
            officialCache[id]?.let { return it.second }
        }
        val matches = loadAvailable(fetch)
        officialLock.withLock {
            officialCache[id] = now + (if (matches == null) 2 else minutes) * SPORTS_MINUTE to matches.orEmpty()
        }
        return matches.orEmpty()
    }

    private suspend fun canalBroadcasts(now: Long): List<SportsListing> = officialLock.withLock {
        canalCache?.takeIf { it.expiresAt > now }?.let { return@withLock it.entries }
        val result = loadAvailable {
            parseCanalChampionsLeagueBroadcasts(read(CHAMPIONS_LEAGUE_TV_URL))
        }.orEmpty()
        canalCache = CachedListings(result, now + 15 * SPORTS_MINUTE)
        result
    }

    private suspend fun liverpool(now: Long): List<SportsEvent> {
        val fixtures = liverpoolLock.withLock {
            if (now >= liverpoolRefreshAt) {
                val updated = loadAvailable { parseLiverpoolCalendar(read(LIVERPOOL_CALENDAR_URL), json) }
                liverpoolFixtures = updated.orEmpty()
                liverpoolRefreshAt = now + (if (updated == null) 2 else 15) * SPORTS_MINUTE
            }
            liverpoolFixtures
        }
        return fixtures.mapNotNull { fixture ->
            val event = fixture.poster() ?: return@mapNotNull null
            if (event.phaseAt(now) == null) return@mapNotNull null
            if (event.network != null && event.imageUrl != null) return@mapNotNull event
            val tv = footballListing(
                listings(event.startsAt, "Soccer", now),
                fixture.homeTeam.name,
                fixture.awayTeam.name,
                event.startsAt,
            )
            event.copy(network = tv?.network, imageUrl = tv?.imageUrl)
        }
    }

    private suspend fun football(now: Long): List<SportsEvent> {
        if (footballKey.isBlank()) return emptyList()
        val days = footballDays(now)
        val fixtures = fixturesLock.withLock {
            fixturesCache.keys.retainAll(days.toSet())
            days.flatMap { day ->
                val cached = fixturesCache[day]
                if (cached != null && cached.expiresAt > now) return@flatMap cached.fixtures
                val refreshed = loadAvailable {
                    val url = "https://v3.football.api-sports.io/fixtures".toHttpUrl().newBuilder()
                        .addQueryParameter("date", day)
                        .addQueryParameter("timezone", "Europe/Paris")
                        .build()
                    val response: FootballResponse = get(url.toString(), footballKey)
                    if (response.errors?.isEmptyResponse() == false) {
                        throw IOException("Calendrier football indisponible")
                    }
                    response.response.filter {
                        it.teams.home.id != LIVERPOOL_TEAM_ID && it.teams.away.id != LIVERPOOL_TEAM_ID &&
                            (it.teams.home.id in followedTeams || it.teams.away.id in followedTeams)
                    }
                }
                if (refreshed == null) {
                    fixturesCache[day] = CachedFixtures(emptyList(), now + 5 * SPORTS_MINUTE)
                    return@flatMap emptyList()
                }
                var expiresAt = now + 40 * SPORTS_MINUTE
                refreshed.forEach {
                    val start = sportsInstant(it.fixture.date) ?: return@forEach
                    val status = it.fixture.status.short
                    if (status in footballLive ||
                        status == "NS" && start in (now - 15 * SPORTS_MINUTE)..(now + 20 * SPORTS_MINUTE)
                    ) {
                        expiresAt = minOf(expiresAt, now + 3 * SPORTS_MINUTE)
                    } else if (status == "NS" && start > now + 20 * SPORTS_MINUTE) {
                        expiresAt = minOf(expiresAt, start - 20 * SPORTS_MINUTE)
                    }
                }
                fixturesCache[day] = CachedFixtures(refreshed, expiresAt)
                refreshed
            }
        }
        return fixtures.distinctBy { it.fixture.id }.mapNotNull { fixture ->
            val start = sportsInstant(fixture.fixture.date) ?: return@mapNotNull null
            val status = fixture.fixture.status.short
            val live = status in footballLive
            if (status != "NS" && !live) return@mapNotNull null
            val event = SportsEvent(
                id = "football:${fixture.fixture.id}",
                title = "${fixture.teams.home.name} – ${fixture.teams.away.name}",
                subtitle = fixture.league.name,
                startsAt = start,
                endsAt = start + 3 * 60 * SPORTS_MINUTE,
                confirmedLive = live,
            )
            if (event.phaseAt(now) == null || now - start > 4 * 60 * SPORTS_MINUTE) return@mapNotNull null
            val listings = listings(start, "Soccer", now)
            val tv = footballListing(listings, fixture.teams.home.name, fixture.teams.away.name, start)
            event.copy(network = tv?.network, imageUrl = tv?.imageUrl)
        }
    }

    private suspend fun racing(now: Long): List<SportsEvent> {
        val years = listOf(now - 3 * 60 * SPORTS_MINUTE, now + 20 * SPORTS_MINUTE)
            .map { sportsDay(it, "UTC").take(4) }.distinct()
        val races = scheduleLock.withLock {
            if (now >= racingRefreshAt) {
                val updated = years.mapNotNull { year ->
                    loadAvailable {
                        val season: RacingResponse = get("https://api.jolpi.ca/ergast/f1/$year/races/?limit=100")
                        year to season.MRData.RaceTable.Races
                    }
                }.toMap()
                raceSchedules = (raceSchedules + updated).filterKeys { it in years }
                racingRefreshAt = now + (if (updated.size == years.size) 6 * 60 else 5) * SPORTS_MINUTE
            }
            years.flatMap { raceSchedules[it].orEmpty() }
        }

        return races.flatMap { race ->
            val raceStart = race.time?.let { sportsInstant("${race.date}T$it") }
            val sessions = listOfNotNull(
                race.FirstPractice?.let { Triple("Essais libres 1", it, 60) },
                race.SecondPractice?.let { Triple("Essais libres 2", it, 60) },
                race.ThirdPractice?.let { Triple("Essais libres 3", it, 60) },
                race.SprintQualifying?.let { Triple("Qualifications sprint", it, 50) },
                race.Sprint?.let { Triple("Sprint", it, 60) },
                race.Qualifying?.let { Triple("Qualifications", it, 75) },
                race.time?.let { Triple("Course", RaceSlot(race.date, it), 180) },
            )
            sessions.mapNotNull { (label, slot, duration) ->
                val start = sportsInstant("${slot.date}T${slot.time}") ?: return@mapNotNull null
                val event = SportsEvent(
                    id = "f1:${race.season}:${race.round}:$label",
                    title = race.raceName,
                    subtitle = "Formule 1 · $label",
                    startsAt = start,
                    endsAt = start + duration * SPORTS_MINUTE,
                )
                if (event.phaseAt(now) == null) return@mapNotNull null
                val official = officialRacingBroadcast(race.season, race.Circuit.circuitId, label)
                val tv = if (official == null) {
                    listings(start, "Motorsport", now).firstOrNull {
                        val names = if (label == "Course") listOf(race.raceName) else f1SessionNames(race.raceName, label)
                        names.any { name -> CatalogSearchQuery.normalize(it.eventName) == CatalogSearchQuery.normalize(name) } &&
                            kotlin.math.abs(it.startsAt - start) <= 5 * SPORTS_MINUTE
                    }
                } else null
                val artwork = if (official?.imageUrl == null && tv?.imageUrl == null && raceStart != null) {
                    listings(raceStart, "Motorsport", now).firstOrNull {
                        CatalogSearchQuery.normalize(it.eventName) == CatalogSearchQuery.normalize(race.raceName)
                    }?.imageUrl
                } else null
                event.copy(
                    title = official?.title ?: event.title,
                    network = official?.network ?: tv?.network,
                    imageUrl = official?.imageUrl ?: tv?.imageUrl ?: artwork,
                )
            }
        }
    }

    private suspend fun listings(start: Long, sport: String, now: Long): List<SportsListing> {
        val day = sportsDay(start, "UTC")
        return listingsLock.withLock {
            val query = ListingQuery(day, sport)
            listingsCache.entries.removeAll { it.value.expiresAt <= now }
            listingsCache[query]?.let { return@withLock it.entries }
            loadAvailable {
                val base = "https://www.thesportsdb.com/".toHttpUrl().newBuilder()
                    .addPathSegments("api/v1/json").addPathSegment(listingsKey).addPathSegment("eventstv.php")
                    .addQueryParameter("d", day)
                    .addQueryParameter("s", sport)
                    .addQueryParameter("a", "France")
                    .build()
                val response: TvResponse = get(base.toString())
                val entries = response.tvevents.orEmpty().mapNotNull {
                    if (it.strCountry != "France") return@mapNotNull null
                    val startsAt = sportsInstant(it.strTimeStamp.orEmpty()) ?: return@mapNotNull null
                    SportsListing(
                        eventName = it.strEvent,
                        startsAt = startsAt,
                        network = it.strChannel?.takeIf(String::isNotBlank),
                        imageUrl = listOf(it.strEventThumb, it.strEventBanner, it.strEventPoster)
                            .firstOrNull { url -> url?.startsWith("https://") == true },
                    )
                }
                listingsCache[query] = CachedListings(entries, now + 15 * SPORTS_MINUTE)
                entries
            }.orEmpty()
        }
    }

    private inline fun <reified T> get(url: String, key: String? = null): T =
        json.decodeFromString<T>(read(url, key))

    private fun read(url: String, key: String? = null): String = read(Request.Builder().url(url).apply {
        if (key != null) header("x-apisports-key", key)
    }.build())

    private fun read(request: Request): String {
        val identified = request.newBuilder().header("User-Agent", "Popcorn/0.1 (Android TV)").build()
        return client.newCall(identified).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Réponse sportive indisponible")
            response.body.string()
        }
    }

    private inline fun <T> loadAvailable(block: () -> T): T? = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private data class CachedFixtures(val fixtures: List<FixtureItem>, val expiresAt: Long)
    private data class ListingQuery(val day: String, val sport: String)
    private data class CachedListings(val entries: List<SportsListing>, val expiresAt: Long)
}

private const val LIVERPOOL_TEAM_ID = 40
private val followedTeams = setOf(48, 85, 541, 529, 42, 50) // Nantes, PSG, Real, Barça, Arsenal, City
private val footballLive = setOf("1H", "HT", "2H", "ET", "BT", "P", "LIVE")

private fun footballDays(now: Long): List<String> =
    listOf(now - 3 * 60 * SPORTS_MINUTE, now, now + 20 * SPORTS_MINUTE)
        .map { sportsDay(it, "Europe/Paris") }.distinct()

private fun f1SessionNames(raceName: String, session: String): List<String> {
    val english = when (session) {
        "Essais libres 1" -> "Practice 1"
        "Essais libres 2" -> "Practice 2"
        "Essais libres 3" -> "Practice 3"
        "Qualifications sprint" -> "Sprint Qualifying"
        "Qualifications" -> "Qualifying"
        else -> "Sprint"
    }
    return listOf("$raceName $session", "$raceName $english")
}

private data class RacingBroadcast(val title: String, val network: String, val imageUrl: String)

private fun officialRacingBroadcast(season: String, circuitId: String, session: String): RacingBroadcast? {
    // CANAL+ announced these individual broadcasts for the 2026 Las Vegas weekend.
    if (season != "2026" || circuitId != "vegas") return null
    val channel = when (session) {
        "Essais libres 1", "Essais libres 2", "Essais libres 3", "Qualifications" -> "CANAL+ SPORT"
        "Course" -> "CANAL+"
        else -> return null
    }
    return RacingBroadcast(
        "GP de Las Vegas",
        channel,
        // Official photo from the preceding Las Vegas edition.
        "https://media.formula1.com/image/upload/c_lfill%2Cw_960/q_auto/v1740000001/" +
            "fom-website/2025/Las%20Vegas/GENERAL%20CROP%20-%202025-11-23T055321.315.webp",
    )
}

@Serializable
private data class FootballResponse(
    val response: List<FixtureItem> = emptyList(),
    val errors: kotlinx.serialization.json.JsonElement? = null,
)
private fun kotlinx.serialization.json.JsonElement.isEmptyResponse(): Boolean = when (this) {
    kotlinx.serialization.json.JsonNull -> true
    is kotlinx.serialization.json.JsonArray -> isEmpty()
    is kotlinx.serialization.json.JsonObject -> isEmpty()
    else -> false
}

@Serializable private data class FixtureItem(val fixture: Fixture, val league: League, val teams: Teams)
@Serializable private data class Fixture(val id: Int, val date: String, val status: FixtureStatus)
@Serializable private data class FixtureStatus(val short: String)
@Serializable private data class League(val name: String)
@Serializable private data class Teams(val home: Team, val away: Team)
@Serializable private data class Team(val id: Int, val name: String)

@Serializable private data class RacingResponse(val MRData: RaceData)
@Serializable private data class RaceData(val RaceTable: RaceTable)
@Serializable private data class RaceTable(val Races: List<Race>)
@Serializable private data class Circuit(val circuitId: String)
@Serializable private data class RaceSlot(val date: String, val time: String)
@Serializable
private data class Race(
    val season: String,
    val round: String,
    val raceName: String,
    val Circuit: Circuit,
    val date: String,
    val time: String? = null,
    val FirstPractice: RaceSlot? = null,
    val SecondPractice: RaceSlot? = null,
    val ThirdPractice: RaceSlot? = null,
    val SprintQualifying: RaceSlot? = null,
    val Sprint: RaceSlot? = null,
    val Qualifying: RaceSlot? = null,
)

@Serializable private data class TvResponse(val tvevents: List<TvListing>? = null)
@Serializable
private data class TvListing(
    val strEvent: String,
    val strCountry: String? = null,
    val strTimeStamp: String? = null,
    val strChannel: String? = null,
    val strEventThumb: String? = null,
    val strEventBanner: String? = null,
    val strEventPoster: String? = null,
)

private const val ARSENAL_FIXTURES_QUERY = """
    query FixturesByIds(${'$'}date: String!) {
        fixturesByIds(date: ${'$'}date, competitions: "all", rangeType: "month",
                     teamIds: "4dsgumo7d4zupm2ugsvm4zm4d", timeOffset: 0) {
            matches {
                matchInfo { id date time competition { name } contestant { name clubLogo } }
                liveData { matchDetails { matchStatus } }
            }
        }
    }
"""
