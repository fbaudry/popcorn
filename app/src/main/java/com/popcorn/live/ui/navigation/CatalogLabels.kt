package com.popcorn.live.ui.navigation

import java.util.Locale

data class CatalogMenuLabel(
    val title: String,
    val qualifier: String? = null,
) {
    val scopeTitle: String get() = listOfNotNull(title, qualifier).joinToString(" · ")
}

private const val LANGUAGES = "FR|VF|VOSTFR|VO|EN|ENG|UK|US|DE|GER|ES|ESP|IT|ITA|PT|AR|NL|BE|CA|CH|PL|TR|RU|MULTI"
private val languagePrefix = Regex(
    "^(?:\\|\\s*($LANGUAGES)\\s*\\||\\[\\s*($LANGUAGES)\\s*]|($LANGUAGES)\\s*(?:[|:]+|[-–—]\\s))\\s*",
    RegexOption.IGNORE_CASE,
)
private val whitespace = Regex("\\s+")
private val categorySeparator = Regex("\\s*\\|+\\s*")
private val releaseYear = Regex("(?<!\\d)(?:19|20)\\d{2}(?!\\d)")
private val preservedWords = setOf("HD", "FHD", "UHD", "SD", "4K", "8K", "TV", "TV+", "HBO", "BBC", "TF1", "M6", "RTL", "TNT", "OCS", "CNN", "USA", "AMC", "FX", "DC", "DVD", "VIP", "HEVC", "DAZN", "HDR", "SDR", "VOST", "VOSTFR", "AV1", "TS")
private val brandWords = mapOf("NETFLIX" to "Netflix", "DISNEY+" to "Disney+", "APPLE" to "Apple", "YOUTUBE" to "YouTube", "CANAL+" to "Canal+")

/** Display formatting only: catalog identifiers, provider titles and search remain intact. */
fun catalogDisplayTitle(rawTitle: String): String = stripLanguage(rawTitle).first

fun catalogLanguageLabels(rawTitle: String): List<String> = stripLanguage(rawTitle).second.distinct()

fun catalogMenuLabel(rawTitle: String): CatalogMenuLabel {
    val (title, languages) = stripLanguage(rawTitle)
    val separated = title.replace(categorySeparator, " · ").trim(' ', '·')
    val display = if (separated.any(Char::isLetter) && separated.none(Char::isLowerCase)) {
        separated.split(' ').joinToString(" ") { word ->
            when {
                word in preservedWords -> word
                word in brandWords -> brandWords.getValue(word)
                else -> word.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)
            }
        }
    } else {
        separated
    }
    return CatalogMenuLabel(
        title = display.ifBlank { title },
        qualifier = languages.distinct().takeIf { it.isNotEmpty() }?.joinToString(" · "),
    )
}

internal fun stripLanguage(rawTitle: String): Pair<String, List<String>> {
    val original = rawTitle.replace(whitespace, " ").trim()
    var title = original
    val languages = mutableListOf<String>()
    while (true) {
        val match = languagePrefix.find(title) ?: break
        val remainder = title.substring(match.range.last + 1).trim()
        if (remainder.isBlank()) break
        languages += match.groupValues.drop(1).first(String::isNotBlank).uppercase(Locale.ROOT)
        title = remainder
    }
    return title to languages
}

fun catalogMetadataLabel(releaseDate: String?, rating: String?): String {
    val year = catalogReleaseYear(releaseDate)
    val score = rating?.trim()?.replace(',', '.')?.toDoubleOrNull()
        ?.takeIf { it > 0.0 && it <= 10.0 }
        ?.let { "★ ${String.format(Locale.FRANCE, "%.1f", it)}" }
    return listOfNotNull(year, score).joinToString(" · ")
}

fun catalogReleaseYear(releaseDate: String?): String? =
    releaseDate?.let { releaseYear.find(it)?.value }
