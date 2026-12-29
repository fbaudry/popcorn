package com.popcorn.live.catalog

import com.popcorn.live.xtream.XtreamLiveStreamDto
import java.text.Normalizer
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

/** The reference describes stations. Only streams in this account's response can produce rows. */
internal object LiveChannelClassifier {
    const val VERSION = 2
    private val json = Json { ignoreUnknownKeys = true }
    // Keep menu construction independent of loading the 29,000 reference entries.
    val themes = listOf(
        "Généralistes", "Sport", "Cinéma & séries", "Jeunesse", "Information", "Documentaires",
        "Divertissement", "Musique", "Régionales", "Collections", "Radios",
    )

    @OptIn(ExperimentalSerializationApi::class)
    fun classify(
        categories: List<LiveCategory>,
        channels: List<LiveChannel>,
        streams: List<XtreamLiveStreamDto>? = null,
    ): List<LiveChannel> {
        if (channels.isEmpty()) return emptyList()
        val reference = checkNotNull(javaClass.getResourceAsStream("/referentiel-tv.json")).use {
            json.decodeFromStream<TvReference>(it)
        }
        check(reference.version == VERSION && reference.categories == themes)
        val bouquets = categories.associate { it.id to Bouquet(it.name) }
        val empty = Bouquet("")
        fun name(i: Int) = streams?.get(i)?.name ?: channels[i].name
        val lastHeader = mutableMapOf<String, Int>()
        val result = channels.toMutableList()
        for ((i, channel) in channels.withIndex()) {
            if (channel.sectionHeader || header.matches(name(i))) {
                lastHeader[channel.categoryId] = i
                result[i] = channel.copy(sectionHeader = true, popcornCategory = null, popcornLanguage = null)
            }
        }

        // Resolve contradictory bouquet hints across qualities before assigning any row.
        val groups = mutableMapOf<Station, Sources>()
        val sections = mutableMapOf<String, String>()
        for ((i, channel) in channels.withIndex()) {
            val id = channel.categoryId
            val bouquet = bouquets[id] ?: empty
            val raw = name(i)
            val type = channel.streamType
            if (result[i].sectionHeader) {
                val title = sectionTitle(raw)
                // Only these two known final sections extend to the end of their bouquet.
                val bounded = i < lastHeader.getValue(id) ||
                    (bouquet.key == "culture" && title == "decouverte") ||
                    (bouquet.key == "suisse" && title == "sport")
                sections[id] = if (bounded) title else ""
                continue
            }
            val (station, title) = identify(raw, type, bouquet)
            val sources = groups.getOrPut(station) { Sources(title) }
            sources.indices.add(i)
            val context = if (type == "live" && sportPrefix.containsMatchIn(raw)) {
                "Sport"
            } else {
                reference.theme(bouquet.key, type) ?: reference.theme(sections[id], type)
            }
            if (context != null) sources.contexts.add(context)
        }

        val guideIds = streams.orEmpty().mapNotNullTo(mutableSetOf()) { it.epgChannelId?.takeIf(String::isNotBlank)?.lowercase() }
        val byGuide = mutableMapOf<String, Map.Entry<String, StationInfo>>()
        if (guideIds.isNotEmpty()) {
            for (country in reference.chaines.values) {
                for (entry in country) {
                    val id = entry.value.id?.lowercase() ?: continue
                    if (id in guideIds) byGuide[id] = entry
                }
            }
        }
        for ((station, sources) in groups) {
            val (country, bouquet, type, key, language) = station
            val rules = if (country != null) reference.corrections.pays[country] else reference.corrections.bouquets[bouquet]
            val correction = rules?.get(type)?.get(key)
            var entry = if (type == "live") reference.chaines[country]?.get(key) else null
            if (type == "live" && entry == null && streams != null) {
                // A guide ID alone cannot identify a station or transfer a scoped correction.
                val guide = sources.indices.mapNotNull { streams[it].epgChannelId?.takeIf(String::isNotBlank)?.lowercase() }
                    .distinct().singleOrNull()
                entry = byGuide[guide]?.takeIf { it.key == key }?.value
            }
            val theme = correction?.categorie ?: reference.resolve(station, entry, sources)
            val spoken = if (language == "?") null else language ?: correction?.langue ?: entry?.langue
            for (i in sources.indices) {
                result[i] = channels[i].copy(popcornCategory = theme, popcornLanguage = spoken, sectionHeader = false)
            }
        }
        return result
    }
}

@Serializable
private data class TvReference(
    val version: Int,
    val categories: List<String>,
    val chaines: Map<String, Map<String, StationInfo>>,
    val corrections: Corrections,
    val bouquets: Map<String, BouquetRule>,
    val mots: Map<String, List<String>>,
) {
    fun theme(key: String?, type: String): String? =
        bouquets[key]?.takeIf { type in it.types }?.categorie

    fun resolve(station: Station, entry: StationInfo?, sources: Sources): String? {
        if (station.type == "radio_streams") return theme("*", station.type)
        if (entry?.prioritaire == true) return entry.categorie
        if (station.type == "live" && station.country == "FR" && regionalFrance3.containsMatchIn(sources.name)) {
            return "Régionales"
        }
        if (sources.contexts.size > 1) return null
        val official = entry?.categorie?.takeIf {
            station.language == null || entry.langue == null || station.language == entry.langue
        }
        val context = sources.contexts.singleOrNull()
        if (context != null) {
            return context.takeIf { it == "Collections" || official == null || it == official }
        }
        if (station.type != "live") return null
        val words = CatalogSearchQuery.normalize(sources.name).split(nonLetter)
        val signals = mots.filterValues { tokens -> tokens.any { it in words } }.keys
        if (official != null) return official.takeIf { signals.isEmpty() || it in signals }
        return signals.singleOrNull()
    }
}

@Serializable
private data class Corrections(
    val pays: Map<String, Map<String, Map<String, StationInfo>>>,
    val bouquets: Map<String, Map<String, Map<String, StationInfo>>>,
)

@Serializable
private data class StationInfo(
    val id: String? = null,
    val categorie: String? = null,
    val langue: String? = null,
    val prioritaire: Boolean = false,
)

@Serializable
private data class BouquetRule(val types: List<String>, val categorie: String)

private class Bouquet(val original: String) {
    private val prefix = prefix(original)
    private val title = prefix.second.replace(englishPrefix, "").replace(tvSuffix, "")
    val country = countries[prefix.first] ?: editions[key(title)]
    val key = key(title.replace("FHD-HD", "FHD HD").replace(video, "")).replace(decade, "topseries")
}

private data class Station(
    val country: String?,
    val bouquet: String?,
    val type: String,
    val key: String,
    val language: String?,
)

// Keep the first spelling for whole-word hints, outside the normalized station key.
private class Sources(val name: String) {
    val indices = mutableListOf<Int>()
    val contexts = mutableSetOf<String>()
}

private fun identify(raw: String, type: String, bouquet: Bouquet): Pair<Station, String> {
    val (tag, title) = prefix(raw.replace(exYu, ""))
    var name = if (tag == "RS") title.replace(serbian, "") else title
    if (tag != null) name = name.replace(sport, "")
    var country = countries[tag] ?: bouquet.country
    if (tag == null && unknownEdition.containsMatchIn(name)) country = null
    val hints = languageTag.findAll(name).map { languages.getValue(it.groupValues[1].lowercase()) }.toMutableSet()
    if (tag == "BE-NL") hints.add("nld")
    if (tag == "CA-" && name.startsWith("FR|")) {
        hints.add("fra")
        name = name.removePrefix("FR|").trim()
    }
    if (hints.size == 1) name = name.replace(languageTag, "").trim()
    name = name.replace(video, "").replace(spaces, " ").trim()
    val normalized = key(name).ifEmpty {
        name = raw
        key(raw)
    }
    val language = if (hints.size > 1) "?" else hints.singleOrNull()
    val scope = if (country == null) bouquet.original.ifEmpty { raw } else null
    return Station(country, scope, type, normalized, language) to name
}

private fun key(value: String): String =
    Normalizer.normalize(value.lowercase().replace("+", "plus"), Normalizer.Form.NFD).filter(Char::isLetterOrDigit)

private fun prefix(value: String): Pair<String?, String> {
    val match = prefixCode.find(value)
    val tag = match?.groupValues?.get(1)?.uppercase()
    return if (match != null && tag in countries) tag to value.substring(match.range.last + 1).trim()
        else null to value.trim()
}

private fun sectionTitle(raw: String): String = key(
    raw.replace(sectionSymbols, " ").trim().replace(spaces, " ").replace(sectionStart, "").replace(sectionEnd, ""),
)

private val countries = "FR BE TR NL DE IT PT ES GR EG SI QA MA TN PK BG RS HR MQ GP CA MK RE SA PL BR RO CH UK FR-4"
    .split(" ").associateWith { it } + mapOf(
    "SW" to "CH", "RUS" to "RU", "ALB" to "AL", "UKR" to "UA", "USA" to "US", "ISR" to "IL",
    "BH" to "BA", "SRB" to "RS", "FR-PF" to "PF", "FR-YT" to "YT", "BE-NL" to "BE", "CA-" to "CA",
)
private val editions = mapOf(
    "germany" to "DE", "netherlands" to "NL", "canada" to "CA", "quebec" to "CA", "uk" to "UK",
    "usa" to "US", "israel" to "IL", "brazil" to "BR", "polska" to "PL", "romania" to "RO",
    "ukraine" to "UA", "russian" to "RU", "serbie" to "RS", "tunisie" to "TN", "bulgarie" to "BG",
    "bosnahercegovina" to "BA", "albanie" to "AL", "grece" to "GR",
)
private val languages = mapOf(
    "fr" to "fra", "de" to "deu", "nl" to "nld", "es" to "spa",
    "it" to "ita", "en" to "eng", "pt" to "por", "ar" to "ara",
)
private val header = Regex(
    """(?:[•●★▬✮].*[•●★▬✮]|BE\| Chaînes .+\|BE|(?:[\w -]+[|:]\s*)?(?:-{3,}|={3,}).*(?:-{3,}|={3,})|DSTV \|DSTV NETWORK\| DSTV)""",
    RegexOption.IGNORE_CASE,
)
private val video = Regex(
    """(?:\s+(?:FULL[ -]?HD|FHD\+*|HD\+*|HEVC|4K|H\.?26[45]|SD|UHD|HDR|1080P|720P|2160P|BKP|BACKUP))+(?=\s+(?:EVENT|\(EVENT\)|\[.{2,4}\])$|$)""",
    RegexOption.IGNORE_CASE,
)
private val prefixCode = Regex("""^[|\[↕]*([A-Z0-9-]{1,6})\s*[|:]\s*""", RegexOption.IGNORE_CASE)
private val languageTag = Regex("""[\[(]\s*(fr|de|nl|es|it|en|pt|ar)\s*[\])]""", RegexOption.IGNORE_CASE)
private val unknownEdition = Regex("""^\|?(AF|AR|LT|SCA|MMA|IPSW|NOEL|DSTV|EN|OSN)\|""", RegexOption.IGNORE_CASE)
private val sportPrefix = Regex(""": SPORT\s*\|""", RegexOption.IGNORE_CASE)
private val sport = Regex("""^SPORT\s*\|\s*""", RegexOption.IGNORE_CASE)
private val regionalFrance3 = Regex("""^france\s+3\s+\p{L}""", RegexOption.IGNORE_CASE)
private val englishPrefix = Regex("""^\|EN\|\s*""", RegexOption.IGNORE_CASE)
private val tvSuffix = Regex("""\s*\|\s*(?:☾\s*)?TV\s*$""", RegexOption.IGNORE_CASE)
private val exYu = Regex("""^Ex-Yu\|\s*""", RegexOption.IGNORE_CASE)
private val serbian = Regex("""^SRB\s*\|\s*""", RegexOption.IGNORE_CASE)
private val decade = Regex("""^topseries\d{8}$""")
private val sectionStart = Regex("""^(?:BE Chaînes|SW|DSTV|PORTUGAL)\s+""", RegexOption.IGNORE_CASE)
private val sectionEnd = Regex("""\s+(?:BE|OTT)$""", RegexOption.IGNORE_CASE)
private val sectionSymbols = Regex("[^a-zA-ZÀ-ÿ0-9+ ]")
private val spaces = Regex("""\s+""")
private val nonLetter = Regex("""[^\p{L}]+""")
