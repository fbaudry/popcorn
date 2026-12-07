package com.popcorn.live.ui.navigation

import com.popcorn.live.catalog.CatalogSearchQuery

internal fun catalogCategoryEmoji(title: String): String {
    val name = CatalogSearchQuery.normalize(title)
    val words = name.split(' ').toSet()
    return when {
        "sportifs" in words && "evenements" in words -> "📅"
        words.any { it in sports } -> "⚽"
        words.any { it in cinema } -> "🎬"
        words.any { it in series } -> "🎞️"
        words.any { it in music } -> "🎵"
        words.any { it in news } -> "📰"
        words.any { it in children } -> "👶"
        words.any { it in documentaries } -> "🌍"
        words.any { it in comedy } -> "😂"
        words.any { it in horror } -> "👻"
        words.any { it in animation } -> "🎨"
        words.any { it in platforms } -> "📺"
        else -> countryEmoji.entries.firstOrNull { (country, _) ->
            name == country || name.startsWith("$country ")
        }?.value ?: "📁"
    }
}

private val sports = setOf("sport", "sports", "deportes", "desporto", "spor", "dazn")
private val cinema = setOf("cinema", "cine", "films", "film", "filmes", "movies", "sinema")
private val series = setOf("series", "serie")
private val music = setOf("musique", "music", "musica", "muzik", "radio")
private val news = setOf("info", "infos", "information", "actualites", "news", "notizie", "haber")
private val children = setOf("enfants", "jeunesse", "kids", "bambini", "infantis", "ninos", "cocuk")
private val documentaries = setOf("documentaire", "documentaires", "documentary", "culture", "cultura")
private val comedy = setOf("comedie", "comedies", "comedy", "humour")
private val horror = setOf("horreur", "horror", "halloween")
private val animation = setOf("animation", "anime", "manga")
private val platforms = setOf("pluto", "rakuten", "netflix", "disney", "prime", "apple")
private val countryEmoji = mapOf(
    "france" to "🇫🇷",
    "belgique" to "🇧🇪", "belgium" to "🇧🇪",
    "suisse" to "🇨🇭", "sw suisse" to "🇨🇭",
    "italie" to "🇮🇹", "italia" to "🇮🇹",
    "portugal" to "🇵🇹",
    "espagne" to "🇪🇸", "espana" to "🇪🇸",
    "allemagne" to "🇩🇪", "germany" to "🇩🇪",
    "royaume uni" to "🇬🇧", "u k" to "🇬🇧", "uk" to "🇬🇧",
    "etats unis" to "🇺🇸", "u s a" to "🇺🇸", "usa" to "🇺🇸",
    "canada" to "🇨🇦", "quebec" to "🇨🇦",
    "pays bas" to "🇳🇱", "netherlands" to "🇳🇱",
    "grece" to "🇬🇷",
    "pologne" to "🇵🇱", "polska" to "🇵🇱",
    "ukraine" to "🇺🇦",
    "turquie" to "🇹🇷",
    "tunisie" to "🇹🇳",
    "maroc" to "🇲🇦",
    "algerie" to "🇩🇿",
    "bresil" to "🇧🇷", "brazil" to "🇧🇷",
    "international" to "🌐",
)
