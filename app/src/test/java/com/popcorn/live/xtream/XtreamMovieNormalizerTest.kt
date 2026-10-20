package com.popcorn.live.xtream

import com.popcorn.live.catalog.MediaItem
import com.popcorn.live.catalog.MediaKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XtreamMovieNormalizerTest {
    @Test
    fun enrichesMovieWithoutChangingCatalogIdentity() {
        val response = Json { ignoreUnknownKeys = true }.decodeFromString<XtreamVodInfoResponseDto>(
            """{
                "info": {
                    "name":"Le grand voyage", "plot":"Une histoire &amp; un retour.",
                    "movie_image":"https://example.test/poster.jpg", "genre":"Aventure",
                    "rating":8.2, "releasedate":"2024-02-01", "duration_secs":"8100",
                    "director":"Camille Martin", "cast":["Alex Dupont","Sam Durand"],
                    "backdrop_path":["", "https://example.test/backdrop.jpg"]
                },
                "movie_data":{"stream_id":999,"container_extension":".mkv"}
            }""",
        )
        val result = XtreamMovieNormalizer.details(response, fallback())
        assertEquals(42, result.movie.id)
        assertEquals("10", result.movie.categoryId)
        assertEquals("Le grand voyage", result.movie.name)
        assertEquals("Une histoire & un retour.", result.movie.plot)
        assertEquals("mkv", result.movie.containerExtension)
        assertEquals("8.2", result.movie.rating)
        assertEquals(8_100_000L, result.durationMillis)
        assertEquals("Alex Dupont, Sam Durand", result.cast)
        assertEquals("https://example.test/backdrop.jpg", result.backdropUrl)
    }

    @Test
    fun emptyDetailsPreserveCachedPlaybackAndMetadata() {
        val cached = fallback()
        val result = XtreamMovieNormalizer.details(
            XtreamVodInfoResponseDto(info = XtreamVodInfoDto(name = " ", plot = "null", movieImage = "N/A")),
            cached,
        )
        assertEquals(cached, result.movie)
        assertNull(result.durationMillis)
        assertNull(result.director)
        assertNull(result.backdropUrl)
    }

    @Test
    fun normalizesClockAndMinuteDurationsWhenSecondsAreUnavailable() {
        val clock = XtreamMovieNormalizer.details(
            XtreamVodInfoResponseDto(info = XtreamVodInfoDto(duration = JsonPrimitive("02:15:30"))), fallback(),
        )
        val minutes = XtreamMovieNormalizer.details(
            XtreamVodInfoResponseDto(info = XtreamVodInfoDto(durationMin = JsonPrimitive(98))), fallback(),
        )
        assertEquals(8_130_000L, clock.durationMillis)
        assertEquals(5_880_000L, minutes.durationMillis)
    }

    @Test
    fun rejectsInvalidDurationsAndUnusableArtwork() {
        listOf("-1:20:00", "02:99:00", "999999999999999999999:00", "135").forEach { duration ->
            val result = XtreamMovieNormalizer.details(
                XtreamVodInfoResponseDto(info = XtreamVodInfoDto(
                    durationSecs = JsonPrimitive("NaN"),
                    duration = JsonPrimitive(duration),
                    backdropPath = JsonPrimitive("not-a-url"),
                )), fallback(),
            )
            assertNull(duration, result.durationMillis)
            assertNull(result.backdropUrl)
        }
    }
}

private fun fallback() = MediaItem(
    id = 42, kind = MediaKind.Movies, name = "Un voyage", categoryId = "10",
    posterUrl = "https://example.test/cached.jpg", plot = "Un résumé", genre = "Drame",
    rating = "7.1", releaseDate = "2023", containerExtension = "mp4", sortOrder = 4,
)
