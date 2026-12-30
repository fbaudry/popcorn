package com.popcorn.live.ui.home

import com.popcorn.live.catalog.CatalogSearchQuery
import com.popcorn.live.ui.media.mediaTitlePresentation
import com.popcorn.live.ui.onboarding.CategoryNames
import com.popcorn.live.ui.onboarding.premiereGenreLabels

private val genreMoods = mapOf(
    "Aventure" to Mood.Escape, "Fantastique" to Mood.Escape, "Science-fiction" to Mood.Escape,
    "Animation" to Mood.Escape, "Animés" to Mood.Escape,
    "Comédie" to Mood.Laugh,
    "Action" to Mood.Thrill, "Policier" to Mood.Thrill, "Thriller" to Mood.Thrill, "Horreur" to Mood.Thrill,
    "Drame" to Mood.Feel, "Romance" to Mood.Feel, "Jeunesse" to Mood.Feel,
)

// Keep the extra mood vocabulary that isn't a standalone onboarding genre.
private fun String.extraMood(): Mood? = when (this) {
    "voyage", "voyages" -> Mood.Escape
    "humour", "humor" -> Mood.Laugh
    "mystere", "mysteres", "policiere", "policieres" -> Mood.Thrill
    "dramatique", "dramatiques", "familiaux" -> Mood.Feel
    else -> null
}

private val categorySeparator = Regex("""[|:/,·•&+–—]+|\s+-\s+""")
private val wrappers = setOf("film", "films", "movie", "movies", "serie", "series", "vod", "cinema", "et", "and")

// A channel or platform name can contain a genre word. Accept only complete genre labels
// or combinations of recognized words, and ignore broad multi-genre categories.
private fun categoryMoods(raw: String): Set<Mood> = buildSet {
    for (part in mediaTitlePresentation(raw, null).title.split(categorySeparator)) {
        val words = CatalogSearchQuery.normalize(part).split(' ').filterNot { it in wrappers }
        val label = words.joinToString(" ")
        if (label.length < 3) continue
        val exact = premiereGenreLabels(label, exact = true)
        if (exact.isNotEmpty()) exact.mapNotNullTo(this, genreMoods::get)
        else {
            val matches = words.mapNotNull { word ->
                word.extraMood() ?: premiereGenreLabels(word, exact = true).firstNotNullOfOrNull(genreMoods::get)
            }
            if (matches.size == words.size) addAll(matches)
        }
    }
}.takeIf { it.size <= 2 }.orEmpty()

/** Classify each distinct signal once per ranked home sample, independently of D-pad focus. */
internal class HomeMoods(cards: List<HomeCard.Title>, categories: CategoryNames = emptyMap()) {
    private val byKey: Map<String, Set<Mood>>

    init {
        val byGenre = mutableMapOf<String, Set<Mood>>()
        val byCategory = mutableMapOf<String, Set<Mood>>()
        byKey = cards.associate { card ->
            val item = card.item
            val genre = item.genre
            val moods = if (!genre.isNullOrBlank()) {
                byGenre.getOrPut(genre) {
                    val normalized = CatalogSearchQuery.normalize(genre)
                    buildSet {
                        premiereGenreLabels(normalized, exact = false).mapNotNullTo(this, genreMoods::get)
                        normalized.split(' ').mapNotNullTo(this) { it.extraMood() }
                    }
                }
            } else {
                val source = categories[item.kind to item.categoryId]
                if (source == null) emptySet() else byCategory.getOrPut(source) { categoryMoods(source) }
            }
            card.key to moods
        }
    }

    fun matches(card: HomeCard.Title, mood: Mood) = mood == Mood.Any || mood in byKey[card.key].orEmpty()
    fun hasClue(card: HomeCard.Title) = !byKey[card.key].isNullOrEmpty()
}

/** Move only as many titles as the next visible window needs. Keep all other ranks intact. */
internal fun List<HomeCard>.variedAfter(previous: HomeShelf?): List<HomeCard> {
    if (previous == null || size <= SHELF_CAPACITY) return this
    val seen = previous.cards.take(SHELF_CAPACITY).mapTo(mutableSetOf()) { it.key }
    if (take(SHELF_CAPACITY).none { it.key in seen }) return this
    val visible = asSequence().map { it.key }.filterNot { it in seen }.take(SHELF_CAPACITY).toMutableSet()
    // When overlap is unavoidable keep the highest ranked repeats in their original order.
    for (card in this) {
        if (visible.size == SHELF_CAPACITY) break
        visible += card.key
    }
    val (head, rest) = partition { it.key in visible }
    return head + rest
}
