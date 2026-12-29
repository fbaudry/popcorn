package com.popcorn.live.ui.media

import com.popcorn.live.ui.navigation.catalogReleaseYear
import com.popcorn.live.ui.navigation.stripLanguage

data class MediaTitlePresentation(
    val title: String,
    val versionLabels: List<String> = emptyList(),
)

private const val VERSION_TOKENS = "FHD|HD|UHD|4K|HEVC|MULTI|VOSTFR|VFF|VFQ|VF"
private val versionPrefix = Regex("""^(?:\|\s*(VFF|VFQ)\s*\||\[(VFF|VFQ)]|(VFF|VFQ)\s*[|:])\s*(?=\S)""")
private val qualityPrefix = Regex("""^\|?(4[Kk]|UHD|FHD|HD)(-HDR)?\s*\|\s*(?=\S)""")
private val versionToken = Regex("^(?:$VERSION_TOKENS)$")
private val versionSuffix = Regex(
    "(?:\\s+[-–—]\\s*|\\s*[-–—]\\s+|\\s*[|·•/]\\s*|\\s+)" +
        "(?:($VERSION_TOKENS)|\\[($VERSION_TOKENS)]|\\(($VERSION_TOKENS)\\))$",
)
internal val titleYear = Regex("\\s+\\(((?:19|20)\\d{2})\\)$")
internal val bareTitleYear = Regex("\\s+(?:[-–—|·•/]\\s*)?((?:19|20)\\d{2})$")

/** Movie/series display only. Matching stays case-sensitive to avoid consuming title words. */
fun mediaTitlePresentation(rawTitle: String, displayedReleaseDate: String?): MediaTitlePresentation {
    val (original, languages) = stripLanguage(rawTitle)
    var prefixLanguages = languages.distinct()
    val displayedYear = catalogReleaseYear(displayedReleaseDate)
    val reversedLabels = mutableListOf<String>()
    var title = original
    // Preserve the provider's literal VP code without inferring a language or audio track.
    if (title.endsWith(") VP") && titleYear.containsMatchIn(title.dropLast(3))) {
        reversedLabels += "VP"
        title = title.dropLast(3)
    }
    if (title.startsWith("VF") || title.startsWith("|") || title.startsWith("[")) {
        versionPrefix.find(title)?.let {
            prefixLanguages = prefixLanguages + it.groupValues.drop(1).first(String::isNotEmpty)
            title = title.removePrefix(it.value)
        }
    }
    qualityPrefix.find(title)?.let {
        prefixLanguages = prefixLanguages + it.groupValues[1].uppercase()
        if (it.groupValues[2].isNotEmpty()) prefixLanguages = prefixLanguages + "HDR"
        title = title.removePrefix(it.value)
    }
    var removedReleaseYear = false
    var retainedYear = ""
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
        if (!removedReleaseYear && year != null) {
            val remainder = title.substring(0, year.range.first).trim()
            if (remainder.isEmpty()) break
            if (year.groupValues[1] != displayedYear) retainedYear = year.value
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
    return MediaTitlePresentation((title + retainedYear).ifBlank { original }, (prefixLanguages + reversedLabels.asReversed()).distinct())
}

// Very short catalogue durations can be unreliable. Never reinterpret seconds as minutes.
internal fun movieDurationLabel(durationMillis: Long?): String? = durationMillis
    ?.takeIf { it >= 120_000L }
    ?.let(::playbackTimeLabel)
