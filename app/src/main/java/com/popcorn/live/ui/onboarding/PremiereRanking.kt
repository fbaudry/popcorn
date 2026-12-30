package com.popcorn.live.ui.onboarding

import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.catalog.isSportsChannel
import com.popcorn.live.catalog.programmeTitleKey
import com.popcorn.live.ui.live.isSectionLabel
import com.popcorn.live.ui.media.mediaLanguageCode
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.media.movieYear
import com.popcorn.live.ui.navigation.catalogReleaseYear
import java.util.ArrayDeque

private val genres = mapOf(
    "Science-fiction" to listOf("science fiction", "sci fi", "scifi", "sf", "ciencia ficcion"),
    "Action" to listOf("action", "accion", "azione"),
    "Comédie" to listOf("comedie", "comedies", "comedy", "comedia", "commedia", "sitcom"),
    "Thriller" to listOf("thriller", "thrillers", "suspense"),
    "Aventure" to listOf("aventure", "aventures", "adventure", "adventures", "aventura", "avventura"),
    "Drame" to listOf("drame", "drames", "drama", "dramatic", "drammatico"),
    "Fantastique" to listOf("fantastique", "fantasy", "fantasia", "fantastico", "fantastiques"),
    "Policier" to listOf("policier", "policiers", "crime", "crimes", "polar", "mystery", "criminel"),
    "Animation" to listOf("animation", "animations", "animated", "animacion", "dessins animes", "anime", "animes", "manga"),
    "Romance" to listOf("romance", "romances", "romantique", "romantic", "romantica"),
    "Horreur" to listOf("horreur", "horror", "terror", "slasher"),
    "Histoire" to listOf("histoire", "historique", "history", "historical", "historicos"),
)

private val themes = mapOf(
    "Sport" to listOf("sport", "sports", "sportif", "sportifs", "deportes"),
    "Documentaires" to listOf("documentaire", "documentaires", "documentary", "documentaries", "docuseries"),
    "Télévision" to listOf("telefilm", "telefilms", "tv movie", "tv movies", "tv show", "reality tv"),
    "Jeunesse" to listOf("jeunesse", "famille", "familial", "family", "enfants", "kids", "children"),
    "Animés" to listOf("anime", "animes", "manga", "japanimation", "japanese animation"),
    "Divertissement" to listOf("divertissement", "entertainment", "reality", "telerealite", "variete", "varietes"),
    "Musique" to listOf("musique", "musical", "music", "concert", "concerts"),
)

private val disciplines = listOf(
    listOf("football", "soccer", "foot", "ligue 1", "champions league"),
    listOf("tennis", "roland garros", "wimbledon", "atp", "wta"),
    listOf("rugby", "top 14", "six nations"),
    listOf("formule 1", "formula 1", "f1", "grand prix"),
    listOf("basket", "basketball", "nba", "euroligue", "euroleague"),
    listOf("cyclisme", "cycling", "tour de france", "vuelta", "giro"),
)

private val clubAliases = mapOf(
    "psg" to listOf("paris sg", "paris saint germain"),
    "marseille" to listOf("om", "olympique de marseille"),
    "lyon" to listOf("olympique lyonnais"),
    "ligue des champions" to listOf("champions league", "ucl"),
    "six nations" to listOf("6 nations"),
    "euroligue" to listOf("euroleague"),
    "tour de france" to listOf("le tour"),
)

private val frenchLabels = setOf("FR", "VF", "VFF", "VFQ")
private val languageLabels = listOf(
    frenchLabels, setOf("EN", "ENG"), setOf("ES", "ESP"), setOf("DE", "GER"), setOf("IT", "ITA"),
)
private val countryLabels = setOf("BE", "CA", "CH", "UK", "US")
private fun isEditionLabel(label: String) = label in countryLabels || mediaLanguageCode(label) != null
private val spokenLanguageLabels = listOf(
    setOf("fra", "fre", "fr", "fr-fra", "fr-can", "fr-fr", "fr-ca"),
    setOf("eng", "en"), setOf("spa", "es"), setOf("deu", "ger", "de"), setOf("ita", "it"),
)
private val regionLabels = listOf(
    listOf("france"), listOf("belgique", "belgium"), listOf("suisse", "switzerland"),
    listOf("canada", "quebec"), listOf("luxembourg"),
)
private val regionCodes = listOf("FR", "BE", "CH", "CA", "LU")
private val regionPrefix = Regex(
    """^\s*(?:\|\s*|\[\s*)?([a-z]{2}(?:-[a-z]{2})?)\s*(?:\]|\||:|[-–—]\s)\s*""",
    RegexOption.IGNORE_CASE,
)
private val countryCodes = (regionCodes + listOf(
    "UK", "GB", "US", "DE", "ES", "IT", "AR", "PT", "NL", "PL", "TR", "GR", "RU", "AL", "AU", "BR", "CN",
    "DZ", "EG", "HR", "IE", "IN", "JP", "MA", "MX", "NO", "PK", "RO", "RS", "SE", "TN", "UA",
)).toSet()

private fun key(value: String) = CatalogSearchQuery.normalize(value.replace("+", " plus "))

private fun String.hasTerm(term: String): Boolean {
    var start = indexOf(term)
    while (start >= 0) {
        val end = start + term.length
        if ((start == 0 || this[start - 1] == ' ') && (end == length || this[end] == ' ')) return true
        start = indexOf(term, start + 1)
    }
    return false
}

private fun String.hasAny(terms: List<String>) = terms.any(::hasTerm)

private fun String.explicitRegion(): String? {
    val code = regionPrefix.find(this)?.groupValues?.get(1)?.uppercase()?.substringBefore('-')
    return if (code == "SW") "CH" else code?.takeIf { it in countryCodes }
}

private fun namedRegion(normalized: String): String? =
    regionLabels.indexOfFirst { normalized.hasAny(it) }.takeIf { it >= 0 }?.let(regionCodes::get)

private data class PremiereTags(val genres: List<String>, val themes: Set<String>) {
    fun matches(kind: MediaKind, label: String) = when (label) {
        "Cinéma" -> kind == MediaKind.Movies
        "Séries" -> kind == MediaKind.Series
        "Télévision" -> kind == MediaKind.Series || label in themes
        "Divertissement" -> "Comédie" in genres || label in themes
        else -> label in genres || label in themes
    }
}

private data class CategoryClues(
    val labels: List<String>,
    val tags: PremiereTags,
    val locale: String?,
    val name: String,
)

private fun genreTags(normalized: String) = PremiereTags(
    genres.filterValues { normalized.hasAny(it) }.keys.toList(),
    themes.filterValues { normalized.hasAny(it) }.keys,
)

private fun categoryClues(raw: String): CategoryClues {
    val presentation = mediaTitlePresentation(raw, null)
    val normalized = key(presentation.title)
    return CategoryClues(
        presentation.versionLabels,
        genreTags(normalized),
        raw.explicitRegion() ?: raw.uppercase().takeIf { it in countryCodes } ?: namedRegion(normalized),
        normalized,
    )
}

private fun MediaItem.premiereTags(category: CategoryClues?): PremiereTags {
    val metadata = genre?.let(::key).orEmpty()
    val exact = genreTags(metadata)
    if (category == null) return exact
    // A provider can mix genres inside a catch-all category. Never override an explicit item genre.
    return if (metadata.isBlank()) category.tags else exact
}

internal fun MediaItem.premiereMatches(label: String, categoryName: String? = null): Boolean =
    premiereTags(categoryName?.let(::categoryClues)).matches(kind, label)

internal fun premiereGenreLabels(normalized: String, exact: Boolean): Set<String> {
    if (exact) return genres.filterValues { normalized in it }.keys + themes.filterValues { normalized in it }.keys
    val tags = genreTags(normalized)
    return tags.genres.toSet() + tags.themes
}

private data class MediaClue(
    val item: MediaItem,
    val title: String,
    val key: String,
    val year: String?,
    val labels: List<String>,
    val locale: String?,
    val tags: PremiereTags,
    val genreMask: Int,
    val sportText: String,
) {
    val id = item.premiereId()
    val kind = item.kind
}

private fun MediaItem.clues(category: CategoryClues?, tags: PremiereTags = premiereTags(category)): MediaClue {
    val presentation = mediaTitlePresentation(name, releaseDate)
    val labels = presentation.versionLabels
    val fallbackLabels = category?.labels.orEmpty().filter {
        !isEditionLabel(it) || labels.none(::isEditionLabel)
    }
    return MediaClue(
        this, presentation.title, programmeTitleKey(presentation.title), catalogReleaseYear(releaseDate) ?: presentation.movieYear(),
        (labels + fallbackLabels).distinct(),
        category?.locale, tags,
        tags.genres.fold(0) { mask, genre -> mask or (1 shl PremiereOptions.genres.indexOf(genre)) },
        if ("Sport" in tags.themes) key(listOf(presentation.title, category?.name).filterNotNull().joinToString(" ")) else "",
    )
}

// "Toutes les langues" can still request "Avec le français en tête".
internal val Premiere.discoveryLanguage: Int
    get() {
        val selected = prefs.getOrElse(1) { 0 }
        return if (selected !in languageLabels.indices && prefs.getOrElse(4) { 0 } == 0) 0 else selected
    }

private class PremiereTaste(val draft: Premiere) {
    val language = draft.prefs.getOrElse(1) { 0 }
    val audio = draft.prefs.getOrElse(2) { 0 }
    val fallback = draft.prefs.getOrElse(3) { 0 }
    val international = draft.prefs.getOrElse(4) { 0 }
    val quality = draft.prefs.getOrElse(5) { 0 }
    val locale = regionCodes.getOrNull(draft.prefs.firstOrNull() ?: 0)
    val interests = draft.interests.toSet()
    val sports = (draft.sports + draft.clubs.filterValues { it.isNotEmpty() }.keys)
        .distinct().mapNotNull { index -> disciplines.getOrNull(index)?.let { index to it } }
    val clubs = draft.clubs.mapValues { (_, names) ->
        names.map(::key).filter(String::isNotEmpty).flatMap { listOf(it) + clubAliases[it].orEmpty() }
    }
    val excluded = draft.genres.filterValues { it < 0 }.keys

    fun sportsScore(normalized: String): Int {
        var score = 0
        for ((index, aliases) in sports) {
            val followsDiscipline = normalized.hasAny(aliases)
            val followsClub = normalized.hasAny(clubs[index].orEmpty())
            score = maxOf(score, when {
                followsDiscipline && followsClub -> 19
                followsClub -> 14
                followsDiscipline && clubs[index].isNullOrEmpty() -> 12
                followsDiscipline -> 5
                else -> 0
            })
        }
        return score
    }
}

private class Recommendation {
    var score = 0
        private set
    var reason = "Une idée pour ta prochaine découverte."
        private set
    private var strongest = 0

    fun add(points: Int, explanation: String? = null) {
        score += points
        if (explanation != null && points > strongest) {
            strongest = points
            reason = explanation
        }
    }
}

private fun languagePreference(labels: List<String>, taste: PremiereTaste): Int {
    val preferred = languageLabels.getOrNull(taste.language)
    val french = labels.any(frenchLabels::contains)
    val subtitles = "VOSTFR" in labels
    val knownLanguage = labels.any { label -> languageLabels.any { label in it } }
    return when {
        preferred != null && labels.any(preferred::contains) -> 9
        taste.language == 0 && subtitles -> 4
        preferred != null && knownLanguage -> -4
        preferred == null && taste.international == 0 && french -> 6
        preferred == null && taste.international == 0 && subtitles -> 3
        else -> 0
    }
}

private fun MediaClue.audioPreference(taste: PremiereTaste): Int = when (taste.audio) {
    0 -> when {
        "VFF" in labels -> 5
        taste.fallback == 0 && "VOSTFR" in labels -> 2
        taste.fallback == 1 && "VFQ" in labels -> 2
        taste.fallback == 2 && ("VO" in labels || "VOSTFR" in labels) -> 2
        else -> 0
    }
    1 -> when {
        "VFQ" in labels -> 5
        taste.fallback == 0 && "VOSTFR" in labels -> 2
        taste.fallback == 1 && "VFF" in labels -> 2
        taste.fallback == 2 && ("VO" in labels || "VOSTFR" in labels) -> 2
        else -> 0
    }
    2 -> if ("VOSTFR" in labels || "VO" in labels) 5 else 0
    3 -> if (labels.any(languageLabels[1]::contains)) 5 else 0
    else -> 0
}

private data class Reference(val clue: MediaClue, val rating: String?, val consulted: Boolean)

private fun recommendation(clue: MediaClue, taste: PremiereTaste, references: List<Reference>): Recommendation =
    Recommendation().apply {
        val draft = taste.draft
        when (draft.ratings[clue.id]) {
            "love" -> add(24, "Tu as marqué ce titre parmi ceux que tu adores.")
            "wish" -> add(23, "Tu as indiqué que tu veux voir ce titre.")
            "more" -> add(15, "Tu as demandé davantage de suggestions comme celle-ci.")
            "less" -> add(-21)
            "no", "seen" -> add(-35)
        }
        val preferred = clue.tags.genres.filter { (draft.genres[it] ?: 0) > 0 }
        val favorite = preferred.maxByOrNull { draft.genres.getValue(it) }
        if (favorite != null) {
            val loved = draft.genres.getValue(favorite) >= 2
            val verb = if (loved) "adores" else "aimes"
            add((if (loved) 13 else 7) + minOf(3, preferred.size - 1), "Tu as indiqué que tu ${verb} le genre « $favorite ».")
        }
        taste.interests.firstOrNull { clue.tags.matches(clue.kind, it) }?.let {
            add(5, "Tu as choisi « $it » parmi tes centres d’intérêt.")
        }
        when (draft.pace) {
            "Un épisode", "En série" -> if (clue.kind == MediaKind.Series) add(6, "Un épisode à découvrir, selon ton rythme du moment.")
            "Un film" -> if (clue.kind == MediaKind.Movies) add(6, "Un titre à regarder le temps d’un film, comme tu l’as choisi.")
        }
        if (clue.sportText.isNotEmpty()) {
            add(taste.sportsScore(clue.sportText), "Ce titre rejoint tes choix de sports et de rendez-vous.")
        }
        val languageReason = if ("VOSTFR" in clue.labels && clue.labels.none(frenchLabels::contains) &&
            (taste.language == 0 || taste.language !in languageLabels.indices)
        ) {
            "Le catalogue signale des sous-titres en français."
        } else {
            "Le catalogue signale un titre dans la langue que tu privilégies."
        }
        add(languagePreference(clue.labels, taste), languageReason)
        add(clue.audioPreference(taste), "Le catalogue signale une version qui correspond à tes préférences de lecture.")
        if (taste.international == 2 && clue.locale != null && clue.locale == taste.locale) {
            add(8, "Ce titre figure dans une rubrique de ton pays.")
        }

        var liked = 0
        var similar: Reference? = null
        var avoidance = 0
        var history = 0
        var consulted: Reference? = null
        for (reference in references) {
            if (reference.clue.id == clue.id || reference.clue.key == clue.key && reference.clue.kind == clue.kind) continue
            val shared = Integer.bitCount(reference.clue.genreMask and clue.genreMask)
            val documentary = "Documentaires" in clue.tags.themes && "Documentaires" in reference.clue.tags.themes
            if (shared == 0 && !documentary) continue
            val affinity = maxOf(shared, 1)
            val weight = when (reference.rating) {
                "love" -> minOf(10, affinity * 3)
                "more" -> minOf(8, affinity * 2)
                else -> 0
            }
            if (weight > liked) {
                liked = weight
                similar = reference
            }
            if (reference.rating == "less") avoidance = maxOf(avoidance, minOf(3, affinity))
            if (reference.consulted && affinity > history) {
                history = affinity
                consulted = reference
            }
        }
        similar?.let { add(liked, "Dans le même registre que « ${it.clue.title} », que tu as apprécié.") }
        consulted?.let { add(minOf(3, history + 1), "Dans le même registre que « ${it.clue.title} », que tu as consulté.") }
        add(-avoidance)
    }

private fun List<MediaClue>.references(taste: PremiereTaste): List<Reference> {
    val history = if (taste.draft.learning) taste.draft.history.takeLast(12).toSet() else emptySet()
    return asSequence().mapNotNull { clue ->
        if (clue.tags.genres.any { it in taste.excluded }) return@mapNotNull null
        val rating = taste.draft.ratings[clue.id]
        val consulted = clue.id in history && rating != "no" && rating != "less"
        if (!consulted && rating != "love" && rating != "more" && rating != "less") return@mapNotNull null
        Reference(clue, rating, consulted)
    }.distinctBy { it.clue.id }.toList()
}

/** Shares title metadata precedence and explicit feedback with Première without creating synthetic titles. */
internal class PremiereCategoryScorer(viewer: Premiere?) {
    private val taste = PremiereTaste(viewer ?: Premiere())

    fun estimate(category: MediaCategory): CategorySignal {
        val (labels, tags) = categoryClues(category.name)
        val genre = tags.genres.maxOfOrNull { taste.draft.genres[it] ?: 0 } ?: 0
        val interest = taste.interests.any { tags.matches(category.kind, it) }
        val score = languagePreference(labels, taste) + 7 * genre + if (interest) 5 else 0
        return CategorySignal(score, tags.topic)
    }

    private fun eligible(category: MediaCategory, items: List<MediaItem>): List<MediaClue> {
        if (items.isEmpty() || items.any { it.kind != category.kind || it.categoryId != category.id }) return emptyList()
        val source = categoryClues(category.name)
        return items.mapNotNull { item ->
            val clue = item.clues(source)
            when {
                clue.tags.genres.any { it in taste.excluded } -> null
                taste.draft.ratings[clue.id] in blockedOpinions -> null
                else -> clue
            }
        }
    }

    fun preview(category: MediaCategory, items: List<MediaItem>): List<MediaItem> =
        eligible(category, items).map { it.item }

    fun sample(category: MediaCategory, items: List<MediaItem>): CategorySignal? {
        val clues = eligible(category, items)
        if (clues.isEmpty()) return null
        val topics = clues.mapNotNull { it.tags.topic }
        val preferred = clues.count { it.prefersLanguage(taste) }
        val total = clues.sumOf { recommendation(it, taste, emptyList()).score }
        val topic = topics.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return CategorySignal(total / clues.size, topic, preferred > clues.size / 2)
    }

    private val PremiereTags.topic get() = genres.firstOrNull() ?: themes.firstOrNull()
}

private val blockedOpinions = setOf("no", "seen")

private fun MediaClue.prefersLanguage(taste: PremiereTaste): Boolean =
    languageLabels.getOrNull(taste.draft.discoveryLanguage)?.any { it in labels } == true

private data class RankedTitle(val clue: MediaClue, val score: Int)

// Stable ties preserve the category rotation chosen by the local sampler.
private val titleOrder = compareByDescending<RankedTitle> { it.score }
    .thenByDescending { !it.clue.item.posterUrl.isNullOrBlank() }

internal fun rankPremiere(
    items: List<MediaItem>,
    draft: Premiere,
    casting: Boolean = false,
    categories: Map<Pair<MediaKind, String>, String> = emptyMap(),
): List<MediaItem> {
    val taste = PremiereTaste(draft)
    val categoryClues = items.asSequence().map { it.kind to it.categoryId }.distinct()
        .associateWith { key -> categories[key]?.let(::categoryClues) }
    val clues = items.map { item -> item.clues(categoryClues[item.kind to item.categoryId]) }
    val references = clues.references(taste)
    val byTitle = clues.groupBy { it.kind to it.key.ifEmpty { it.id } }
    val ranked = ArrayList<RankedTitle>(byTitle.size)
    for (editions in byTitle.values) {
        val onlyYear = editions.mapNotNull(MediaClue::year).distinct().singleOrNull()
        for (work in editions.groupBy { it.year ?: onlyYear }.values) {
            if (work.any { clue -> clue.tags.genres.any { it in taste.excluded } }) continue
            val blocked = work.filter { draft.ratings[it.id] in blockedOpinions }
            if (blocked.isNotEmpty() && !casting) continue
            var best: RankedTitle? = null
            for (clue in blocked.ifEmpty { work }) {
                val candidate = RankedTitle(clue, recommendation(clue, taste, references).score)
                if (best == null || titleOrder.compare(candidate, best) < 0) best = candidate
            }
            if (best != null) ranked += best
        }
    }
    ranked.sortWith(titleOrder)
    val varied = ranked.distinctBy { it.clue.id }.withDiscovery(draft.surprise)
    return varied.withLanguageLead(taste).map { it.clue.item }
}

// Reserve the first visible cards per format, keeping the discovery order within
// each group. Explicit interest outranks language. Unknown editions remain reachable.
private fun List<RankedTitle>.withLanguageLead(taste: PremiereTaste): List<RankedTitle> {
    if (taste.draft.discoveryLanguage !in languageLabels.indices || none { it.clue.prefersLanguage(taste) }) return this
    val taken = IntArray(MediaKind.entries.size)
    val (lead, rest) = partition { (clue, _) ->
        val eligible = when (taste.draft.ratings[clue.id]) {
            "love", "wish", "more" -> true
            "less", "no", "seen" -> false
            else -> clue.prefersLanguage(taste)
        }
        val index = clue.kind.ordinal
        val showFirst = eligible && taken[index] < 4
        if (showFirst) taken[index]++
        showFirst
    }
    return lead + rest
}

internal fun premiereReason(
    item: MediaItem,
    draft: Premiere,
    categoryName: String? = null,
    relatedItems: List<MediaItem> = emptyList(),
    categories: Map<Pair<MediaKind, String>, String> = emptyMap(),
): String {
    val taste = PremiereTaste(draft)
    val category = categoryName ?: categories[item.kind to item.categoryId]
    val references = relatedItems.asSequence()
        .filter { it.premiereId() in draft.ratings || (draft.learning && it.premiereId() in draft.history) }
        .map { it.clues(categories[it.kind to it.categoryId]?.let(::categoryClues)) }
        .toList().references(taste)
    return recommendation(item.clues(category?.let(::categoryClues)), taste, references).reason
}

private data class Variety(val kind: MediaKind, val genre: String?)

private fun List<RankedTitle>.withDiscovery(amount: Int): List<RankedTitle> {
    val diversity = amount.coerceIn(0, 100)
    if (diversity == 0 || size < 2) return this
    val buckets = linkedMapOf<Variety, ArrayDeque<RankedTitle>>()
    for (title in this) {
        val key = Variety(title.clue.kind, title.clue.tags.genres.firstOrNull())
        buckets.getOrPut(key) { ArrayDeque() }.addLast(title)
    }
    if (buckets.size == 1) return this
    val picked = HashSet<String>()
    val kinds = mutableMapOf<MediaKind, Int>()
    val primaryGenres = mutableMapOf<String?, Int>()
    val result = ArrayList<RankedTitle>(size)
    // Only the visible suggestions need a diversity pass. The rest keep their base order.
    repeat(minOf(size, 48)) {
        val bucket = buckets.maxBy { (variety, entries) ->
            entries.first.score * 200 - diversity * (
                3 * kinds.getOrDefault(variety.kind, 0) + 6 * primaryGenres.getOrDefault(variety.genre, 0)
            )
        }
        val (variety, entries) = bucket
        val title = entries.removeFirst()
        if (entries.isEmpty()) buckets.remove(variety)
        picked += title.clue.id
        kinds[variety.kind] = kinds.getOrDefault(variety.kind, 0) + 1
        primaryGenres[variety.genre] = primaryGenres.getOrDefault(variety.genre, 0) + 1
        result += title
    }
    filterTo(result) { it.clue.id !in picked }
    return result
}

private val videoQuality = Regex(
    """(?:\s*[-–—|·/\[(]?\s*(FULL[ -]?HD|FHD\+*|UHD|4K|2160P|1080P|HD\+*|720P|SD|HDR|HEVC|H\.?26[45]|LOW|BKP|BACKUP)\b[\])]?)+$""",
    RegexOption.IGNORE_CASE,
)
private val stationHeader = Regex("""^(?:[•●★▬✮]{2,}|[-=]{3,}).*(?:[•●★▬✮]{2,}|[-=]{3,})$""")
private val shiftedStation = Regex("""(?:\bplus (?:1|2|24)|^replay\b|\breplay$|\b247$|\b24 7$)""")
private val placeholderStation = Regex("""^(?:live events?|evenements? direct|events?|no signal|hors service)(?: \d+)?$""")
private val stationLanguageTag = Regex("""[\[(](FR|EN|ES|DE|IT)[])]$""", RegexOption.IGNORE_CASE)

private data class StationClues(val region: String?, val name: String, val category: String)

private fun stationClues(name: String): StationClues {
    val region = name.explicitRegion()
    val withoutRegion = if (region != null) name.replaceFirst(regionPrefix, "").trim() else name.trim()
    val normalized = key(withoutRegion)
    return StationClues(
        region ?: name.uppercase().takeIf { it in countryCodes } ?: namedRegion(normalized),
        withoutRegion,
        normalized,
    )
}

private data class RankedStation(val item: LiveChannel, val score: Int, val picked: Int)

private val stationOrder = compareBy<RankedStation> { it.picked }
    .thenByDescending { it.score }
    .thenBy { it.item.sortOrder }.thenBy { it.item.streamId }

private fun stationQuality(note: String, preference: Int): Int {
    val level = when {
        note.hasAny(listOf("4k", "uhd", "2160p")) -> 4
        note.hasAny(listOf("full hd", "fullhd", "fhd", "1080p")) -> 3
        note.hasAny(listOf("hd", "720p")) -> 2
        note.hasAny(listOf("sd", "low")) -> 1
        else -> 0
    }
    val score = when (preference) {
        2 -> if (level == 3) 4 else if (level == 2) 3 else level.coerceAtMost(2)
        3 -> if (level == 2) 4 else if (level == 1) 3 else 0
        4 -> if (level == 2) 4 else level.coerceAtMost(3)
        else -> level
    }
    return score - if (note.hasAny(listOf("bkp", "backup"))) 8 else 0
}

private fun stationLanguage(channel: LiveChannel, tag: String?, region: String?): Int? {
    val spoken = channel.popcornLanguage?.lowercase()?.takeIf(String::isNotBlank)
    if (spoken != null) return spokenLanguageLabels.indexOfFirst { spoken in it }
    if (tag != null) return languageLabels.indexOfFirst { tag in it }
    return when (region) {
        "FR" -> 0
        "GB", "UK", "US", "AU", "IE" -> 1
        "ES", "MX" -> 2
        "DE" -> 3
        "IT" -> 4
        else -> null
    }
}

internal fun premiereStations(
    items: List<LiveChannel>,
    draft: Premiere,
    limit: Int = 12,
    categoryNames: Map<String, String> = emptyMap(),
    checkCancellation: () -> Unit = {},
): List<LiveChannel> {
    if (limit <= 0) return emptyList()
    val taste = PremiereTaste(draft)
    val selections = draft.channels.distinct().withIndex().associate { it.value to it.index }
    val categories = categoryNames.mapValues { (_, name) -> stationClues(name) }
    // Keep only the best visible stations. The worst admitted score can only improve.
    val chosen = mutableMapOf<String, RankedStation>()
    var worst: Map.Entry<String, RankedStation>? = null
    for ((index, channel) in items.withIndex()) {
        if (index % 64 == 0) checkCancellation()
        if (channel.streamId <= 0 || channel.isSectionLabel || channel.streamType != "live") continue
        val raw = channel.name.trim()
        if (raw.isEmpty() || stationHeader.matches(raw)) continue
        val category = categories[channel.categoryId]
        val explicitRegion = raw.explicitRegion()
        val withoutRegion = if (explicitRegion != null) raw.replaceFirst(regionPrefix, "").trim() else raw
        val qualityTag = videoQuality.find(withoutRegion)
        val withoutQuality = qualityTag?.let { withoutRegion.substring(0, it.range.first).trim() } ?: withoutRegion
        val languageTag = stationLanguageTag.find(withoutQuality)
        val display = languageTag?.let { withoutQuality.substring(0, it.range.first).trim() } ?: withoutQuality
        val station = key(display)
        if (station.isEmpty() || placeholderStation.matches(station)) continue
        val picked = selections[channel.streamId] ?: Int.MAX_VALUE
        val region = explicitRegion ?: category?.region ?: namedRegion(station)
        val language = stationLanguage(channel, languageTag?.groupValues?.get(1)?.uppercase(), region)
        var score = when {
            language == taste.language && taste.language in languageLabels.indices -> 18
            taste.language !in languageLabels.indices && taste.international == 0 && language == 0 -> 9
            taste.language in languageLabels.indices && language != null -> -12
            else -> 0
        }
        if (region != null && region == taste.locale) score += if (taste.international == 2) 21 else 13
        val theme = channel.popcornCategory.orEmpty()
        if (theme == "Généralistes") score += 12
        val interest = when (theme) {
            "Généralistes", "Information", "Régionales" -> "Télévision" in taste.interests
            "Cinéma & séries" -> "Cinéma" in taste.interests || "Séries" in taste.interests
            "Jeunesse" -> "Jeunesse" in taste.interests || "Animés" in taste.interests
            else -> theme in taste.interests
        }
        if (interest) score += 10
        val sportsClues = if (taste.sports.isEmpty() && "Sport" !in taste.interests) "" else
            station + " " + category?.category.orEmpty()
        if (sportsClues.isNotEmpty()) {
            val isSport = theme == "Sport" || isSportsChannel(channel, category?.name)
            val namedDiscipline = taste.sports.any { (_, aliases) -> station.hasAny(aliases) }
            if (isSport || namedDiscipline) score += 8 + taste.sportsScore(sportsClues)
        }
        if (!channel.streamIcon.isNullOrBlank()) score += 5
        val quality = qualityTag?.value?.let(::key).orEmpty().ifEmpty { category?.category.orEmpty() }
        score += stationQuality(quality, taste.quality)
        if (theme == "Radios" || picked == Int.MAX_VALUE && shiftedStation.containsMatchIn(station)) continue
        if (theme == "Collections") score -= 26
        val candidate = RankedStation(channel, score, picked)
        val last = worst
        if (last != null && stationOrder.compare(candidate, last.value) >= 0) continue
        val key = station.replace(" ", "")
        val current = chosen[key]
        if (current != null && stationOrder.compare(candidate, current) >= 0) continue
        val duplicate = chosen.entries.firstOrNull { it.value.item.streamId == channel.streamId && it.key != key }
        if (duplicate != null) {
            if (stationOrder.compare(candidate, duplicate.value) >= 0) continue
            chosen.remove(duplicate.key)
        }
        if (chosen.size == limit && current == null && last != null) chosen.remove(last.key)
        chosen[key] = candidate
        worst = if (chosen.size == limit) chosen.maxWithOrNull { a, b -> stationOrder.compare(a.value, b.value) } else null
    }
    return chosen.values.sortedWith(stationOrder).map { it.item }
}
