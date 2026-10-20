package com.popcorn.live.ui.media

import com.popcorn.live.ui.navigation.catalogDisplayTitle
import com.popcorn.live.ui.navigation.catalogLanguageLabels
import com.popcorn.live.ui.navigation.catalogReleaseYear

data class MediaTitlePresentation(
    val title: String,
    val versionLabels: List<String> = emptyList(),
)

private const val VERSION_TOKENS = "FHD|HD|UHD|4K|HEVC|MULTI|VOSTFR|VF"
private val versionToken = Regex("^(?:$VERSION_TOKENS)$")
private val versionSuffix = Regex(
    "(?:\\s+[-–—]\\s*|\\s*[-–—]\\s+|\\s*[|·•/]\\s*|\\s+)" +
        "(?:($VERSION_TOKENS)|\\[($VERSION_TOKENS)]|\\(($VERSION_TOKENS)\\))$",
)
private val titleYear = Regex("\\s+\\(((?:19|20)\\d{2})\\)$")
private val bareTitleYear = Regex("\\s+(?:[-–—|·•/]\\s*)?((?:19|20)\\d{2})$")

/** Movie/series display only. Matching stays case-sensitive to avoid consuming title words. */
fun mediaTitlePresentation(rawTitle: String, displayedReleaseDate: String?): MediaTitlePresentation {
    val original = catalogDisplayTitle(rawTitle)
    val prefixLanguages = catalogLanguageLabels(rawTitle)
    val displayedYear = catalogReleaseYear(displayedReleaseDate)
    val reversedLabels = mutableListOf<String>()
    var title = original
    var removedReleaseYear = false
    while (true) {
        val suffix = versionSuffix.find(title)
        if (suffix != null) {
            val remainder = title.substring(0, suffix.range.first).trim()
            if (remainder.isEmpty()) break
            reversedLabels += suffix.groupValues.drop(1).first(String::isNotEmpty)
            title = remainder
            continue
        }
        val year = titleYear.find(title)
        if (!removedReleaseYear && year != null && year.groupValues[1] == displayedYear) {
            val remainder = title.substring(0, year.range.first).trim()
            if (remainder.isEmpty()) break
            title = remainder
            removedReleaseYear = true
            continue
        }
        val bareYear = bareTitleYear.find(title)
        if (!removedReleaseYear && bareYear != null && bareYear.groupValues[1] == displayedYear) {
            val remainder = title.substring(0, bareYear.range.first).trim()
                .trimEnd('-', '–', '—', '|', '·', '•', '/').trim()
            // A numeric title is meaningful on its own; an appended date needs a named title.
            if (remainder.any(Char::isLetter)) {
                title = remainder
                removedReleaseYear = true
                continue
            }
        }
        break
    }
    // A title consisting solely of a recognized token must remain meaningful as a title.
    if (versionToken.matches(title) && reversedLabels.isNotEmpty()) {
        return MediaTitlePresentation(original, prefixLanguages)
    }
    return MediaTitlePresentation(title.ifBlank { original }, (prefixLanguages + reversedLabels.asReversed()).distinct())
}
