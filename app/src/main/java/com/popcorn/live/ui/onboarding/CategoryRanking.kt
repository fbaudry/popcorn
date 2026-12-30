package com.popcorn.live.ui.onboarding

import com.popcorn.live.catalog.MediaCategory
import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import com.popcorn.live.ui.media.mediaLanguageCode
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.navigation.catalogMenuLabel

internal data class CategoryChoice(val category: MediaCategory, val label: String)

private val CategoryChoice.key get() = category.kind to category.id
private val CategoryChoice.labelKey get() = category.kind to label.lowercase()

/** Format is shown separately. Keep every source entry, including blank names and homonyms. */
internal fun categoryChoices(categories: List<MediaCategory>): List<CategoryChoice> {
    val names = categories.map { category ->
        val raw = category.name.trim { it.isWhitespace() || it in "«»‹›◌•◆▪►◄" }
        val display = mediaTitlePresentation(raw.ifBlank { category.name }, null)
        val (languages, other) = display.versionLabels.partition { mediaLanguageCode(it) != null }
        val format = if (category.kind == MediaKind.Movies) "Films" else "Séries"
        val title = catalogMenuLabel(display.title).title.ifBlank { "Sans nom" }
        val parts = title.split(" · ").filterNot { it.equals(format, ignoreCase = true) }.ifEmpty { listOf(title) }
        CategoryChoice(category, (parts + other).joinToString(" · ")) to languages
    }
    val counts = names.groupingBy { it.first.labelKey }.eachCount()
    val qualified = names.map { (choice, languages) ->
        if (counts.getValue(choice.labelKey) == 1 || languages.isEmpty()) choice
        else choice.copy(label = (listOf(choice.label) + languages).joinToString(" · "))
    }
    val occupied = qualified.mapTo(mutableSetOf()) { it.labelKey }
    val occurrences = mutableMapOf<Pair<MediaKind, String>, Int>()
    return qualified.map { choice ->
        val key = choice.labelKey
        var number = occurrences.getOrDefault(key, 0) + 1
        var result = choice
        if (number > 1) {
            while (!occupied.add(choice.category.kind to "${key.second} · $number")) number++
            result = choice.copy(label = "${choice.label} · $number")
        }
        occurrences[key] = number
        result
    }
}

internal data class CategorySignal(val score: Int, val topic: String?, val preferredLanguage: Boolean = false)
private data class RatedCategory(val choice: CategoryChoice, val signal: CategorySignal)

/** Only the shortlist needs title reads. A numeric or unfamiliar category can still contain a favorite. */
internal fun categoryCandidates(
    choices: List<CategoryChoice>,
    viewer: Premiere?,
    limit: Int = 64,
): List<CategoryChoice> {
    if (limit <= 0) return emptyList()
    val distinct = choices.distinctBy { it.key }
    if (distinct.size <= limit) return distinct
    val scorer = PremiereCategoryScorer(viewer)
    val ranked = distinct.map { RatedCategory(it, scorer.estimate(it.category)) }.sortedByDescending { it.signal.score }
    val byKind = ranked.groupBy { it.choice.category.kind }
    val selected = byKind.values.flatMapIndexed { index, entries ->
        val otherSize = ranked.size - entries.size
        val share = if (index == 0) (limit + 1) / 2 else limit / 2
        val count = minOf(entries.size, maxOf(share, limit - otherSize))
        entries.sampleCategories(count)
    }.toSet()
    return ranked.filter { it in selected }.map { it.choice }
}

private fun List<RatedCategory>.sampleCategories(count: Int): List<RatedCategory> {
    if (count == size) return this
    if (count <= 1) return take(count)
    val (unknown, known) = partition { it.signal.topic == null }
    // Reserve a quarter of the reads for unknown topics. Spread them across the catalog.
    val slots = minOf(unknown.size, maxOf(count - known.size, (count + 3) / 4))
    val probes = List(slots) { index ->
        unknown[(index.toLong() * (unknown.size - 1) / maxOf(1, slots - 1)).toInt()]
    }
    val themes = known.distinctBy { it.signal.topic }
    return probes + (themes + known).distinct().take(count - slots)
}

internal fun rankedCategories(
    candidates: List<CategoryChoice>,
    viewer: Premiere?,
    samples: Map<Pair<MediaKind, String>, List<MediaItem>>,
): List<CategoryChoice> {
    val scorer = PremiereCategoryScorer(viewer)
    val ranked = candidates.distinctBy { it.key }.mapNotNull { choice ->
        val signal = scorer.sample(choice.category, samples[choice.key].orEmpty()) ?: return@mapNotNull null
        if (signal.topic == null) return@mapNotNull null
        RatedCategory(choice, signal)
    }.sortedWith(compareByDescending<RatedCategory> { it.signal.preferredLanguage }.thenByDescending { it.signal.score })
        .toMutableList()

    // When all topics already fit, keep the strongest picks in front within each format.
    val diversify = ranked.size > 3
    val result = mutableListOf<CategoryChoice>()
    val topics = mutableSetOf<String?>()
    repeat(minOf(3, ranked.size)) {
        val previous = result.lastOrNull()?.category?.kind
        val next = ranked.filter { it.choice.category.kind != previous }.ifEmpty { ranked }
        val pick = next.firstOrNull {
            !diversify || (it.signal.preferredLanguage == next.first().signal.preferredLanguage &&
                it.signal.score >= 0 && it.signal.topic !in topics)
        } ?: next.first()
        topics += pick.signal.topic
        ranked.remove(pick)
        result += pick.choice
    }
    return result + ranked.map { it.choice }
}

/** A refusal beyond the initial sample disqualifies the whole preview, preserving source order in the catalog. */
internal fun CategoryChoice.acceptsPreview(items: List<MediaItem>, viewer: Premiere?): Boolean =
    PremiereCategoryScorer(viewer).sample(category, items) != null
