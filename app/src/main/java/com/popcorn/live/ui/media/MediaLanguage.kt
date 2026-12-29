package com.popcorn.live.ui.media

internal fun mediaLanguageCode(tag: String): String? = when (tag) {
    "VF", "VFF", "VFQ" -> "FR"
    "ENG" -> "EN"
    "GER" -> "DE"
    "ESP" -> "ES"
    "ITA" -> "IT"
    in languageLabels -> tag
    else -> null
}

internal fun mediaLanguageLabel(code: String): String = languageLabels[code] ?: code

private val languageLabels = mapOf(
    "DE" to "Allemand",
    "EN" to "Anglais",
    "AR" to "Arabe",
    "ES" to "Espagnol",
    "FR" to "Français",
    "IT" to "Italien",
    "MULTI" to "Multilingue",
    "NL" to "Néerlandais",
    "PL" to "Polonais",
    "PT" to "Portugais",
    "RU" to "Russe",
    "TR" to "Turc",
    "VO" to "Version originale",
    "VOSTFR" to "VOSTFR",
)
