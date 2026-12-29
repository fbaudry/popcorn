package com.popcorn.live.catalog

internal class LiveChannelOrganization(
    categories: List<LiveCategory>,
    channels: List<LiveChannel>,
) {
    private val categoryKinds = categories.associate { it.id to categoryKind(it.name) }
    private val categoryNames = categories.associate { it.id to CatalogSearchQuery.normalize(it.name) }
    private val frenchCategoryIds = categoryNames.filterValues {
        it == "fr" || it.startsWith("fr ") || it == "france" || it.startsWith("france ")
    }.keys

    private fun organize(channel: LiveChannel): OrganizedChannel? {
        val category = categoryKinds[channel.categoryId] ?: return null
        if ((category == Section.Provider || category == Section.Platforms) && channel.categoryId !in frenchCategoryIds) {
            return null
        }
        val name = channel.name.trim()
        val streamName = name.replace(eventNoteSuffix, "")
        val qualityMatch = qualitySuffix.find(streamName)
        val cleanName = qualityMatch?.let { streamName.substring(0, it.range.first) } ?: streamName
        val section = if ((category == Section.France || category == Section.Sport) && isEvent(name)) {
            Section.Events
        } else {
            category
        }
        val suffix = qualityMatch?.groupValues?.get(1).orEmpty()
        val quality = quality(suffix.ifEmpty { categoryNames[channel.categoryId].orEmpty() })
        val label = if (suffix.contains("hdr", ignoreCase = true)) {
            if (quality == Quality.Unknown) "HDR" else "${quality.label} HDR"
        } else quality.label
        val backup = suffix.contains("bkp", ignoreCase = true) || suffix.contains("backup", ignoreCase = true)
        return OrganizedChannel(
            section = section,
            key = CatalogSearchQuery.normalize(cleanName.replace("+", " plus ")).ifEmpty { "stream:${channel.streamId}" },
            name = cleanName.ifEmpty { channel.name },
            variant = LiveChannelVariant(channel, label + if (backup) " · Secours" else ""),
            priority = quality.priority + if (backup) 10 else 0,
        )
    }

    private val sections: Map<Section, List<LiveChannelGroup>>
    val groupsByStreamId: Map<Int, LiveChannelGroup>
    val allChannels: List<LiveChannel>

    init {
        // A French SD feed can be in France and its HD counterpart in cinema or sport.
        // Never combine a timed event or a foreign namesake with a permanent French station.
        val stations = channels.mapNotNull(::organize).groupBy { entry ->
            val french = entry.variant.channel.categoryId in frenchCategoryIds
            val section = if (french && entry.section != Section.Events) Section.France else entry.section
            // A live station and a continuous replay can share the same name.
            Triple(section, entry.key, entry.variant.channel.streamType)
        }
        val bySection = mutableMapOf<Section, MutableList<Pair<String, LiveChannelGroup>>>()
        val byStream = mutableMapOf<Int, LiveChannelGroup>()
        for (members in stations.values) {
            val first = members.first()
            val variants = members.sortedBy { it.priority }.map { it.variant }
            val group = LiveChannelGroup(variants.first().channel.copy(name = first.name), variants)
            if (variants.size > 1) variants.forEach { byStream[it.channel.streamId] = group }
            for (section in members.map { it.section }.distinct()) {
                bySection.getOrPut(section) { mutableListOf() }.add(first.key to group)
            }
        }
        groupsByStreamId = byStream
        // Lead with national stations when available, before time-shifted and thematic feeds.
        bySection[Section.France]?.sortBy { (name, _) ->
            when (name) {
                "tf1" -> 0
                "france 2" -> 1
                "france 3" -> 2
                "france 4" -> 3
                "france 5" -> 4
                "m6" -> 5
                "arte" -> 6
                else -> 7
            }
        }
        sections = bySection.mapValues { (section, groups) ->
            if (section == Section.Events) orderNumberedEvents(groups) else groups.map { it.second }
        }

        val national = groups(Section.France).asSequence().map { it.channel }
        val (french, other) = channels.partition { it.categoryId in frenchCategoryIds }
        allChannels = groupChannels(national + french.asSequence() + other.asSequence())
    }

    // The grid, search and zap queue resolve each source to the same station.
    fun groupChannels(channels: Sequence<LiveChannel>): List<LiveChannel> =
        channels.map { groupsByStreamId[it.streamId]?.channel ?: it }
            .distinctBy { it.streamId }
            .toList()

    val providerCategories = categories.filter { categoryKinds[it.id] == Section.Provider }
    val platformCategories = categories.filter { categoryKinds[it.id] == Section.Platforms }

    fun groups(section: Section): List<LiveChannelGroup> = sections[section].orEmpty()

    enum class Section(val title: String) {
        France("France"),
        Sport("Sport"),
        Events("Événements sportifs"),
        Cinema("Cinéma"),
        Provider(""),
        Platforms(""),
    }
}

data class LiveChannelVariant(val channel: LiveChannel, val qualityLabel: String)

internal fun List<LiveChannelVariant>.sourceLabels(): List<String> {
    val counts = groupingBy { it.qualityLabel }.eachCount()
    val occurrences = mutableMapOf<String, Int>()
    return map { source ->
        val quality = source.qualityLabel
        if (counts.getValue(quality) == 1) return@map quality
        val occurrence = (occurrences[quality] ?: 0) + 1
        occurrences[quality] = occurrence
        "$quality · Flux $occurrence"
    }
}

internal data class LiveChannelGroup(val channel: LiveChannel, val variants: List<LiveChannelVariant>)

private data class OrganizedChannel(
    val section: LiveChannelOrganization.Section,
    val key: String,
    val name: String,
    val variant: LiveChannelVariant,
    val priority: Int,
)

private enum class Quality(val label: String, val priority: Int) {
    HD("HD", 0),
    FullHD("Full HD", 1),
    UHD("4K", 2),
    SD("SD", 3),
    HEVC("HEVC", 4),
    AVC("H.264", 4),
    Low("Basse définition", 4),
    Unknown("Qualité non précisée", 5),
}

private val qualitySuffix = Regex(
    """\s+((?:(?:full[\s-]*hd|fhd\+*|ultra[\s-]*hd|uhd|4k|2160p|1080p|720p|hd\+*|sd|low|hdr|hevc|h\.?26[45]|bkp|backup)\s*)+)(?:\s*\([^)]*\))*\s*$""",
    RegexOption.IGNORE_CASE,
)
private val numberedEvent = Regex("""(.+?) (\d+)$""")
private val eventName = Regex("""\b(?:live (?:event|match|only|uniquement)|uniquement live|match seulement)\b""")
private val eventNoteSuffix = Regex("""\s*\((?:live (?:event |match )?(?:only|uniquement)|uniquement live)\)$""", RegexOption.IGNORE_CASE)
private val eventSeries = Regex("""^(?:canal live|canal evenement|ligue 1 [a-z]*\s*\d|nba (?:prime|pass|league)|l equipe live|bein sports max)\b""")
private val frenchQualityCategory = Regex("""france(?: (?:sd|hd|full|fhd|uhd|4k|hevc|h26[45]))*""")
private val frenchSportsCategory = Regex("""\bsports?\b""")
private val frenchSportsEventCategory = Regex("""^(?:ligue 1|canal live|roland garros|wimbledon)\b""")

private fun categoryKind(name: String): LiveChannelOrganization.Section {
    val normalized = CatalogSearchQuery.normalize(name)
    val french = normalized.startsWith("fr ")
    val title = normalized.removePrefix("fr ")
    return when {
        title.startsWith("pluto tv") || title.startsWith("rakuten tv") -> LiveChannelOrganization.Section.Platforms
        frenchSportsEventCategory.containsMatchIn(title) ||
            ("dazn" in title && ("live only" in title || "uniquement live" in title || "solo diretto" in title)) ->
            LiveChannelOrganization.Section.Events
        title.startsWith("tv cinema") && french || title.startsWith("cinema ") && french || title == "cinema" ->
            LiveChannelOrganization.Section.Cinema
        french && frenchSportsCategory.containsMatchIn(title) ||
            title in setOf("sport", "sports", "sport france", "sports france", "france sport", "france sports") ->
            LiveChannelOrganization.Section.Sport
        french && (title == "tv" || title.startsWith("tv ")) || frenchQualityCategory.matches(title) ->
            LiveChannelOrganization.Section.France
        else -> LiveChannelOrganization.Section.Provider
    }
}

private fun isEvent(name: String): Boolean {
    val normalized = CatalogSearchQuery.normalize(name)
    return eventName.containsMatchIn(normalized) || eventSeries.containsMatchIn(normalized)
}

private val sportCategory = Regex("""\b(?:sports?|sportifs?|deportes?|desportos?|sporten|spor)\b""")
private val mixedCategory = Regex("""\b(?:actualites?|news|cinema|movies?|divertissement|entertainment)\b""")
private val dedicatedSportChannel = Regex(
    """\b(?:be ?in sports?|eurosport|dazn|rmc sports?|infosport|canal (?:plus )?(?:sports?(?:\s*360)?|foot|live|evenement)|l equipe|espn[2u]?|fox sports?|sky sports?|tnt sports?|sportsnet|sport tv|golf (?:channel|plus)|(?:nba|nfl|mlb|nhl) (?:tv|network)|olympic channel|supersport)\b""",
)

internal fun isSportsChannel(channel: LiveChannel, categoryName: String?): Boolean {
    val section = categoryName?.let(::categoryKind)
    if (section == LiveChannelOrganization.Section.Events) return true

    val category = categoryName?.let(CatalogSearchQuery::normalize).orEmpty()
    if (sportCategory.containsMatchIn(category) && !mixedCategory.containsMatchIn(category)) return true

    val name = CatalogSearchQuery.normalize(channel.name)
    return dedicatedSportChannel.containsMatchIn(name) || eventSeries.containsMatchIn(name)
}

private val fullHd = Regex("""\b(?:full hd|fhd|1080p)\b""")
private val uhd = Regex("""\b(?:4k|uhd|ultra hd|2160p)\b""")
private val hd = Regex("""\b(?:hd|720p)\b""")
private val sd = Regex("""\bsd\b""")
private val low = Regex("""\blow\b""")

private fun quality(value: String): Quality {
    val normalized = CatalogSearchQuery.normalize(value)
    return when {
        fullHd.containsMatchIn(normalized) && uhd.containsMatchIn(normalized) -> Quality.Unknown
        fullHd.containsMatchIn(normalized) -> Quality.FullHD
        uhd.containsMatchIn(normalized) -> Quality.UHD
        hd.containsMatchIn(normalized) -> Quality.HD
        sd.containsMatchIn(normalized) -> Quality.SD
        normalized == "h265" || normalized == "h 265" || normalized == "hevc" -> Quality.HEVC
        normalized == "h264" || normalized == "h 264" -> Quality.AVC
        low.containsMatchIn(normalized) -> Quality.Low
        else -> Quality.Unknown
    }
}

private fun orderNumberedEvents(groups: List<Pair<String, LiveChannelGroup>>): List<LiveChannelGroup> =
    groups.groupBy { (key, _) -> numberedEvent.matchEntire(key)?.groupValues?.get(1) ?: key }
        .values.flatMap { series ->
            series.sortedBy { (key, _) -> numberedEvent.matchEntire(key)?.groupValues?.get(2)?.toIntOrNull() ?: 0 }
                .map { it.second }
        }
