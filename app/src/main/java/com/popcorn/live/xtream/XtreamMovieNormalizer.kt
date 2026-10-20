package com.popcorn.live.xtream

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MovieDetails
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object XtreamMovieNormalizer {
    fun details(response: XtreamVodInfoResponseDto, fallback: MediaItem): MovieDetails {
        val info = response.info
        val movieData = response.movieData
        return MovieDetails(
            movie = fallback.copy(
                name = (clean(info?.name) ?: clean(movieData?.name))
                    ?.let(XtreamNormalizer::cleanMediaTitle) ?: fallback.name,
                posterUrl = clean(info?.movieImage) ?: clean(info?.coverBig) ?: fallback.posterUrl,
                plot = clean(info?.plot) ?: clean(info?.description) ?: fallback.plot,
                genre = clean(info?.genre) ?: fallback.genre,
                rating = text(info?.rating) ?: fallback.rating,
                releaseDate = clean(info?.releaseDate) ?: clean(info?.releaseDateAlt) ?: fallback.releaseDate,
                containerExtension = clean(movieData?.containerExtension)?.trimStart('.')
                    ?.takeIf(String::isNotBlank) ?: fallback.containerExtension,
            ),
            durationMillis = durationMillis(info),
            director = text(info?.director),
            cast = text(info?.cast),
            backdropUrl = image(info?.backdropPath),
        )
    }

    private fun durationMillis(info: XtreamVodInfoDto?): Long? {
        positiveNumber(info?.durationSecs)?.let { return (it * 1_000L).toLong() }
        positiveNumber(info?.durationMin)?.takeIf { it <= MAX_DURATION_SECONDS / 60 }
            ?.let { return (it * 60_000L).toLong() }
        val parts = text(info?.duration)?.split(':') ?: return null
        if (parts.size !in 2..3) return null
        val values = parts.map { it.toLongOrNull() ?: return null }
        if (values.any { it < 0L } || values.drop(1).any { it >= 60L }) return null
        if (values.first() > MAX_DURATION_SECONDS) return null
        val seconds = if (values.size == 3) values[0] * 3_600L + values[1] * 60L + values[2]
        else values[0] * 60L + values[1]
        return seconds.takeIf { it in 1..MAX_DURATION_SECONDS }?.times(1_000L)
    }

    private fun positiveNumber(value: JsonElement?): Double? = text(value)?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 && it <= MAX_DURATION_SECONDS }

    private fun image(value: JsonElement?): String? = when (value) {
        is JsonArray -> value.firstNotNullOfOrNull(::image)
        else -> text(value)?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    }

    private fun text(value: JsonElement?): String? = when (value) {
        is JsonPrimitive -> clean(value.contentOrNull)
        is JsonArray -> value.mapNotNull(::text).joinToString(", ").takeIf(String::isNotBlank)
        else -> null
    }

    private fun clean(value: String?): String? = value?.trim()
        ?.takeUnless { it.isBlank() || it.equals("null", true) || it.equals("N/A", true) }
        ?.replace(Regex("(?i)<br\\s*/?>|</p>"), "\n")
        ?.replace(Regex("<[^>]*>"), "")
        ?.replace("&amp;", "&")
        ?.replace("&quot;", "\"")
        ?.replace("&#39;", "’")
        ?.replace("&nbsp;", " ")
        ?.trim()?.takeIf(String::isNotBlank)

    private const val MAX_DURATION_SECONDS = 7L * 24 * 60 * 60
}
