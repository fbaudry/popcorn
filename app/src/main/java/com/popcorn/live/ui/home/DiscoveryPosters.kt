package com.popcorn.live.ui.home

private const val DISCOVERY_IMAGE_LIMIT = 16

internal fun discoveryPosters(
    shelves: List<HomeShelf>,
    picks: List<HomeCard.Title>,
    visit: Int,
    available: (String?) -> Boolean,
): List<HomeCard.Title> {
    if (shelves.isEmpty()) return emptyList()
    // The cards are bounded previews. Rotate both the first shelf and the first title per shelf.
    val rows = shelves.map { it.cards.filterIsInstance<HomeCard.Title>() }
    val start = visit.mod(rows.size)
    val checked = mutableMapOf<String, Boolean>()
    val selected = mutableListOf<HomeCard.Title>()
    var overlap: HomeCard.Title? = null
    rounds@ for (depth in 0 until rows.maxOf { it.size }) {
        for (offset in rows.indices) {
            // Count failed URLs too, so a broken server cannot trigger a cascade of replacements.
            if (checked.size == DISCOVERY_IMAGE_LIMIT) break@rounds
            val row = rows[(start + offset) % rows.size]
            if (depth >= row.size) continue
            val card = row[(visit.mod(row.size) + depth) % row.size]
            val image = card.image?.trim()
            if (image.isNullOrBlank() || !checked.getOrPut(image) { available(image) }) continue
            if (picks.any { it.key == card.key || it.image?.trim() == image }) {
                if (overlap == null) overlap = card
            } else if (selected.none { it.key == card.key || it.image?.trim() == image }) {
                selected += card
                if (selected.size == discoveryTargets.size) return selected
            }
        }
    }
    return selected.ifEmpty { listOfNotNull(overlap) }
}

// The last illustrated title on a small catalog can only be shown on one side.
// Keep it in discovery and let the other column open its shelves.
internal fun cinemaPosters(
    candidates: List<HomeCard.Title>,
    discovery: List<HomeCard.Title>?,
): List<HomeCard.Title> {
    val reserved = discovery?.singleOrNull() ?: return candidates
    return candidates.filterNot { it.key == reserved.key || it.image?.trim() == reserved.image?.trim() }
}
